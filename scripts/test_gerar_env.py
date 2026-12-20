import base64
import hashlib
import subprocess
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).parent))
import gerar_env

EXEMPLO = """# comentario
SERVICE_TOKEN=troque
JWT_SEGREDO=troque
BIOMETRIA_CHAVE=troque
ACADEMIA_CHAVE_DADOS=troque
ACADEMIA_CHAVE_HMAC=troque
POSTGRES_PASSWORD=troque
ACADEMIA_DB_PASSWORD=troque
BIOMETRIA_DB_PASSWORD=troque
CAMERA_INDICE=0
LIMIAR_SEMELHANCA=0.363
"""

CHAVES_32_BYTES = ["BIOMETRIA_CHAVE", "ACADEMIA_CHAVE_DADOS", "ACADEMIA_CHAVE_HMAC", "JWT_SEGREDO"]


def ler_env(caminho: Path) -> dict[str, str]:
    valores = {}
    for linha in caminho.read_text(encoding="utf-8").splitlines():
        if linha and not linha.startswith("#"):
            nome, valor = linha.split("=", 1)
            valores[nome] = valor
    return valores


@pytest.fixture
def exemplo(tmp_path: Path) -> Path:
    caminho = tmp_path / ".env.example"
    caminho.write_text(EXEMPLO, encoding="utf-8")
    return caminho


def test_cria_env_com_chaves_de_32_bytes(tmp_path, exemplo):
    destino = tmp_path / ".env"

    codigo = gerar_env.gerar(destino, exemplo, forcar=False)

    assert codigo == 0
    valores = ler_env(destino)
    for nome in CHAVES_32_BYTES:
        assert len(base64.b64decode(valores[nome])) == 32, nome


def test_senhas_e_token_sao_trocados_e_diferentes_entre_si(tmp_path, exemplo):
    destino = tmp_path / ".env"

    gerar_env.gerar(destino, exemplo, forcar=False)

    valores = ler_env(destino)
    segredos = [valores[n] for n in gerar_env.SEGREDOS]
    assert "troque" not in segredos
    assert len(set(segredos)) == len(segredos)


def test_mantem_valores_que_nao_sao_segredo(tmp_path, exemplo):
    destino = tmp_path / ".env"

    gerar_env.gerar(destino, exemplo, forcar=False)

    valores = ler_env(destino)
    assert valores["CAMERA_INDICE"] == "0"
    assert valores["LIMIAR_SEMELHANCA"] == "0.363"


def test_recusa_sobrescrever_env_existente_sem_forcar(tmp_path, exemplo):
    destino = tmp_path / ".env"
    destino.write_text("BIOMETRIA_CHAVE=antiga\n", encoding="utf-8")
    hash_antes = hashlib.sha256(destino.read_bytes()).hexdigest()

    codigo = gerar_env.gerar(destino, exemplo, forcar=False)

    assert codigo == 1
    assert hashlib.sha256(destino.read_bytes()).hexdigest() == hash_antes


def test_com_forcar_troca_as_chaves(tmp_path, exemplo):
    destino = tmp_path / ".env"
    destino.write_text("BIOMETRIA_CHAVE=antiga\n", encoding="utf-8")

    codigo = gerar_env.gerar(destino, exemplo, forcar=True)

    assert codigo == 0
    assert ler_env(destino)["BIOMETRIA_CHAVE"] != "antiga"


def test_env_da_raiz_e_ignorado_pelo_git():
    raiz = Path(__file__).resolve().parent.parent
    resultado = subprocess.run(["git", "check-ignore", "-q", ".env"], cwd=raiz, check=False)
    assert resultado.returncode == 0
