import os
import threading
from pathlib import Path

import numpy as np
import pytest

from face_service.cadastro import Amostragem, CadastroCancelado, QualidadeInsuficiente, cadastrar_pessoa_de_teste
from face_service.camera import AbrindoCamera
from face_service.cripto import CifradorDeVetor
from face_service.detector import Rosto
from face_service.qualidade import Qualidade
from face_service.repositorio import RepositorioDeVetores
from tests.falsos.camera_falsa import RelogioFalso

QUADRO = np.zeros((720, 1280, 3), dtype=np.uint8)
ROSTO = Rosto(caixa=(100.0, 100.0, 160.0, 200.0), pontos=((0.0, 0.0),) * 5, confianca=0.95)
BOA = Qualidade(ok=True, motivos=())


def ruim(*motivos: str) -> Qualidade:
    return Qualidade(ok=False, motivos=motivos)


class CameraComRelogio:
    """Cada leitura leva `passo` segundos no relógio falso."""

    def __init__(self, relogio: RelogioFalso, passo: float, abrindo: int = 0):
        self.relogio = relogio
        self.passo = passo
        self.abrindo = abrindo
        self.leituras = 0

    def ler(self) -> np.ndarray:
        self.relogio.agora += self.passo
        self.leituras += 1
        if self.leituras <= self.abrindo:
            raise AbrindoCamera()
        return QUADRO


class DetectorFixo:
    def __init__(self, rosto: Rosto | None = ROSTO):
        self.rosto = rosto

    def detectar_maior(self, _quadro):
        return self.rosto


class AvaliadorEmSequencia:
    """Devolve as qualidades da lista; depois dela, repete a última."""

    def __init__(self, qualidades: list[Qualidade]):
        self.qualidades = list(qualidades)

    def __call__(self, _quadro, _rosto) -> Qualidade:
        return self.qualidades.pop(0) if len(self.qualidades) > 1 else self.qualidades[0]


class VetorizadorComHora:
    """Guarda a hora de cada amostra e devolve um vetor diferente para cada uma."""

    def __init__(self, relogio: RelogioFalso):
        self.relogio = relogio
        self.horas: list[float] = []

    def __call__(self, _quadro, _rosto) -> np.ndarray:
        self.horas.append(self.relogio.agora)
        return np.full(128, len(self.horas), dtype=np.float32)


def montar(passo: float, qualidades: list[Qualidade], detector=None, cancelar=None, abrindo=0, ao_ver=None):
    relogio = RelogioFalso()
    camera = CameraComRelogio(relogio, passo, abrindo)
    vetorizar = VetorizadorComHora(relogio)
    amostragem = Amostragem(
        camera,
        detector or DetectorFixo(),
        AvaliadorEmSequencia(qualidades),
        vetorizar,
        relogio=relogio,
        cancelar=cancelar,
        ao_ver=ao_ver,
    )
    return amostragem, camera, vetorizar, relogio


def test_5_amostras_aprovadas_em_6_s_devolve_5_e_para():
    amostragem, camera, _, relogio = montar(passo=1.2, qualidades=[BOA])

    vetores = amostragem.executar()

    assert len(vetores) == 5
    assert camera.leituras == 5
    assert relogio.agora == pytest.approx(6.0)


def test_amostras_ficam_a_pelo_menos_300_ms_uma_da_outra():
    amostragem, _, vetorizar, _ = montar(passo=0.1, qualidades=[BOA])

    amostragem.executar()

    intervalos = np.diff(vetorizar.horas)
    assert len(vetorizar.horas) == 5
    assert all(intervalo >= 0.3 - 1e-9 for intervalo in intervalos)


def test_3_aprovadas_e_orcamento_esgotado_termina_com_3():
    amostragem, _, _, relogio = montar(passo=1.0, qualidades=[BOA, BOA, BOA, ruim("pouca luz")])

    vetores = amostragem.executar()

    assert len(vetores) == 3
    assert relogio.agora == pytest.approx(20.0)


def test_2_aprovadas_recusa_com_os_2_motivos_mais_frequentes():
    # 20 leituras: 2 boas, 1 "olhe", 9 "pouca luz" e, repetida até o fim, "rosto pequeno" + "pouca luz" (8 vezes)
    qualidades = [BOA, BOA, ruim("olhe para a câmera")] + [ruim("pouca luz")] * 9 + [ruim("rosto pequeno", "pouca luz")]
    amostragem, _, _, _ = montar(passo=1.0, qualidades=qualidades)

    with pytest.raises(QualidadeInsuficiente) as erro:
        amostragem.executar()

    assert erro.value.motivos == ("pouca luz", "rosto pequeno")


def test_sem_rosto_conta_como_motivo():
    amostragem, _, _, _ = montar(passo=1.0, qualidades=[BOA], detector=DetectorFixo(None))

    with pytest.raises(QualidadeInsuficiente) as erro:
        amostragem.executar()

    assert erro.value.motivos == ("nenhum rosto",)


def test_camera_que_nunca_abre_recusa_com_motivo():
    amostragem, _, _, _ = montar(passo=1.0, qualidades=[BOA], abrindo=100)

    with pytest.raises(QualidadeInsuficiente) as erro:
        amostragem.executar()

    assert erro.value.motivos == ("câmera sem imagem",)


def test_espera_a_camera_abrir_dentro_do_orcamento():
    amostragem, _, _, _ = montar(passo=1.0, qualidades=[BOA], abrindo=3)

    assert len(amostragem.executar()) == 5


def test_cancelado_durante_a_amostragem():
    cancelar = threading.Event()
    vistos = []

    def ao_ver(progresso):
        vistos.append(progresso)
        if len(vistos) == 2:
            cancelar.set()

    amostragem, _, _, _ = montar(passo=1.0, qualidades=[BOA], cancelar=cancelar, ao_ver=ao_ver)

    with pytest.raises(CadastroCancelado):
        amostragem.executar()


def test_avisa_o_progresso_a_cada_quadro():
    vistos = []
    amostragem, _, _, _ = montar(passo=1.0, qualidades=[ruim("pouca luz"), BOA], ao_ver=vistos.append)

    amostragem.executar()

    assert vistos[0].aprovadas == 0
    assert vistos[0].qualidade.motivos == ("pouca luz",)
    assert vistos[0].rosto is ROSTO
    assert vistos[-1].aprovadas == 5


def test_cadastro_da_pessoa_de_teste_grava_os_vetores(tmp_path):
    repositorio = RepositorioDeVetores(tmp_path / "biometria.db", CifradorDeVetor(os.urandom(32)))
    amostragem, _, _, _ = montar(passo=1.0, qualidades=[BOA])

    aluno_id, quantidade = cadastrar_pessoa_de_teste("diego", amostragem, repositorio)

    assert quantidade == 5
    assert repositorio.id_do_apelido("diego") == aluno_id
    assert len(repositorio.carregar()) == 5


def test_qualidade_insuficiente_nao_grava_nada(tmp_path):
    repositorio = RepositorioDeVetores(tmp_path / "biometria.db", CifradorDeVetor(os.urandom(32)))
    amostragem, _, _, _ = montar(passo=1.0, qualidades=[BOA, ruim("pouca luz")])

    with pytest.raises(QualidadeInsuficiente):
        cadastrar_pessoa_de_teste("diego", amostragem, repositorio)

    assert repositorio.carregar() == []
    assert repositorio.id_do_apelido("diego") is None


def test_nenhuma_imagem_fora_da_pasta_de_imagens_de_teste():
    """PJ-01: rosto nenhum vai para o disco. Só as fotos de domínio público dos testes existem."""
    raiz = Path(__file__).resolve().parents[1]
    extensoes = {".jpg", ".jpeg", ".png", ".bmp", ".webp"}
    ignoradas = {"imagens", "__pycache__", "models"}

    def ignorada(caminho: Path) -> bool:
        partes = caminho.relative_to(raiz).parts
        return bool(ignoradas.intersection(partes)) or any(parte.startswith(".venv") for parte in partes)

    achadas = [caminho for caminho in raiz.rglob("*") if caminho.suffix.lower() in extensoes and not ignorada(caminho)]

    assert achadas == []
