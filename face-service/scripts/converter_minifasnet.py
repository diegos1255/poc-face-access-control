"""Converte o MiniFASNetV2 oficial (PyTorch) para ONNX, uma vez só (D-3).

O torch fica fora do pyproject principal. Rode numa venv separada:

    py -3.14 -m venv face-service/.venv-conversao
    face-service/.venv-conversao/Scripts/python -m pip install -r face-service/scripts/requisitos-conversao.txt
    face-service/.venv-conversao/Scripts/python face-service/scripts/converter_minifasnet.py

Baixa a arquitetura e os pesos do repositório oficial Silent-Face-Anti-Spoofing (Apache 2.0) num commit fixo,
confere o SHA-256 de cada arquivo e grava face-service/models/minifasnet_v2_2.7_80x80.onnx, já com o softmax
na saída (3 classes; a classe 1 é "pessoa real").
"""

import hashlib
import importlib.util
import sys
import tempfile
import urllib.request
from collections import OrderedDict
from collections.abc import Callable, Mapping
from pathlib import Path

COMMIT = "b6d5f04ad78778917853b25c778acef6d5626d15"
BASE = f"https://raw.githubusercontent.com/minivision-ai/Silent-Face-Anti-Spoofing/{COMMIT}"
ARQUITETURA = ("MiniFASNet.py", f"{BASE}/src/model_lib/MiniFASNet.py",
               "e498c4ec5e1ddfaba62b941a126c19d65aa564999f3309661fe43ee8bf38acd7")
PESOS = ("2.7_80x80_MiniFASNetV2.pth", f"{BASE}/resources/anti_spoof_models/2.7_80x80_MiniFASNetV2.pth",
         "a5eb02e1843f19b5386b953cc4c9f011c3f985d0ee2bb9819eea9a142099bec0")
DESTINO = Path(__file__).resolve().parents[1] / "models" / "minifasnet_v2_2.7_80x80.onnx"
LADO = 80
# o mesmo valor de face_service.vivacidade.SHA256_VIVACIDADE (este script roda na venv de conversão, sem o pacote)
SHA256_ESPERADO = "d3fd0c60fb5d6b7972be1c759b5d8549894be276eeb657a281fd751e6fa59565"
# como no projeto original: get_kernel(80, 80) = ((80 + 15) // 16, (80 + 15) // 16)
KERNEL_CONV6 = ((LADO + 15) // 16, (LADO + 15) // 16)


class ArquivoCorrompido(Exception):
    pass


def baixar_conferido(url: str, sha256: str, destino: Path, baixar: Callable[[str], bytes] | None = None) -> Path:
    conteudo = (baixar or _baixar)(url)
    if hashlib.sha256(conteudo).hexdigest() != sha256:
        raise ArquivoCorrompido(f"SHA-256 diferente do esperado: {destino.name}")
    destino.write_bytes(conteudo)
    return destino


def remover_prefixo_module(pesos: Mapping[str, object]) -> OrderedDict:
    """Os pesos oficiais foram salvos com DataParallel ("module.conv1...")."""
    return OrderedDict((chave.removeprefix("module."), valor) for chave, valor in pesos.items())


def converter(pasta: Path, destino: Path) -> None:
    import torch
    import torch.nn.functional as F

    nome, url, sha = ARQUITETURA
    arquitetura = baixar_conferido(url, sha, pasta / nome)
    nome, url, sha = PESOS
    pesos = baixar_conferido(url, sha, pasta / nome)

    spec = importlib.util.spec_from_file_location("minifasnet_oficial", arquitetura)
    modulo = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(modulo)
    modelo = modulo.MiniFASNetV2(conv6_kernel=KERNEL_CONV6)
    # Os pesos oficiais são de antes do PyTorch 1.6 (formato pickle antigo), que o weights_only=True não lê.
    # O pickle só é aberto depois de conferido o SHA-256 do arquivo do commit fixo do repositório oficial.
    pesos_oficiais = torch.load(pesos, map_location="cpu", weights_only=False)
    modelo.load_state_dict(remover_prefixo_module(pesos_oficiais))
    modelo.eval()

    class ComSoftmax(torch.nn.Module):
        def __init__(self, base: torch.nn.Module):
            super().__init__()
            self.base = base

        def forward(self, entrada: torch.Tensor) -> torch.Tensor:
            return F.softmax(self.base(entrada), dim=1)

    destino.parent.mkdir(parents=True, exist_ok=True)
    exemplo = torch.zeros(1, 3, LADO, LADO)
    torch.onnx.export(
        ComSoftmax(modelo).eval(), (exemplo,), str(destino),
        input_names=["entrada"], output_names=["probabilidades"], opset_version=17, dynamo=False,
    )


def main() -> int:
    try:
        with tempfile.TemporaryDirectory() as pasta:
            converter(Path(pasta), DESTINO)
    except ImportError:
        print("Falta o torch: rode este script na venv de conversão (veja o topo do arquivo).", file=sys.stderr)
        return 1
    except ArquivoCorrompido as erro:
        print(erro, file=sys.stderr)
        return 1
    except OSError as erro:
        print(f"Falha ao baixar ou gravar ({type(erro).__name__}); confira a internet e rode de novo.", file=sys.stderr)
        return 1
    sha = hashlib.sha256(DESTINO.read_bytes()).hexdigest()
    if sha != SHA256_ESPERADO:
        print(f"O ONNX gerado tem SHA-256 {sha}, diferente do esperado {SHA256_ESPERADO}: "
              "outra versão do torch pode exportar diferente; o face-service vai recusar o modelo.", file=sys.stderr)
        return 1
    print(f"Modelo de vivacidade gravado em {DESTINO} (SHA-256 conferido).")
    return 0


def _baixar(url: str) -> bytes:
    pedido = urllib.request.Request(url, headers={"User-Agent": "poc-face-access-control/1.0"})
    with urllib.request.urlopen(pedido, timeout=60) as resposta:
        return resposta.read()


if __name__ == "__main__":
    sys.exit(main())
