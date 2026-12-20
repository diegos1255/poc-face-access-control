import numpy as np

from face_service.camera import AbrindoCamera, Camera, CameraIndisponivel
from face_service.catraca import AZUL, Catraca, ContadorDeQuadros
from face_service.detector import Rosto
from tests.falsos.camera_falsa import CameraFalsa, CapturaFalsa, RelogioFalso

QUADRO = np.zeros((720, 1280, 3), dtype=np.uint8)
ROSTO = Rosto(
    caixa=(100.0, 120.0, 160.0, 200.0),
    pontos=((150.0, 180.0), (210.0, 180.0), (180.0, 220.0), (155.0, 260.0), (205.0, 260.0)),
    confianca=0.97,
)


class DetectorFalso:
    def __init__(self, rosto: Rosto | None):
        self.rosto = rosto

    def detectar_maior(self, _quadro: np.ndarray) -> Rosto | None:
        return self.rosto


def test_camera_indisponivel_mostra_aviso_em_tela_preta():
    catraca = Catraca(CameraFalsa(erro=CameraIndisponivel()), DetectorFalso(None), relogio=RelogioFalso(0.1))

    tela = catraca.passo()

    assert tela.mensagem == "Câmera indisponível"
    assert tela.rosto is None
    assert tela.imagem.shape == (720, 1280, 3)


def test_desenha_retangulo_azul_no_rosto():
    catraca = Catraca(CameraFalsa([QUADRO.copy()]), DetectorFalso(ROSTO), relogio=RelogioFalso(0.1))

    tela = catraca.passo()

    assert tela.rosto is ROSTO
    assert tela.mensagem is None
    assert tuple(tela.imagem[120, 180]) == AZUL
    assert tuple(tela.imagem[200, 100]) == AZUL


def test_sem_rosto_nao_desenha_retangulo():
    catraca = Catraca(CameraFalsa([QUADRO.copy()]), DetectorFalso(None), relogio=RelogioFalso(0.1))

    tela = catraca.passo()

    assert tela.rosto is None
    assert tuple(tela.imagem[120, 180]) == (0, 0, 0)


def test_contador_de_quadros_por_segundo():
    relogio = RelogioFalso(1 / 30)
    contador = ContadorDeQuadros(relogio)

    for _ in range(31):
        fps = contador.marcar()

    assert 29 <= fps <= 31


def test_contador_comeca_em_zero():
    contador = ContadorDeQuadros(RelogioFalso(0.1))

    assert contador.marcar() == 0


def test_abrindo_a_camera_mostra_aviso_de_espera():
    catraca = Catraca(CameraFalsa(erro=AbrindoCamera()), DetectorFalso(None), relogio=RelogioFalso(0.1))

    assert catraca.passo().mensagem == "Abrindo a câmera…"


def test_camera_real_sem_quadros_mostra_indisponivel_em_ate_3_s_desde_a_abertura():
    relogio = RelogioFalso()
    camera = Camera(
        abrir_captura=lambda _i, _b: CapturaFalsa([]), relogio=relogio, dormir=lambda s: None, espera_quadro_novo=0
    )
    catraca = Catraca(camera, DetectorFalso(None), relogio=relogio)

    mensagens = []
    while relogio.agora <= 3.2:
        camera.trabalhar()
        mensagens.append((relogio.agora, catraca.passo().mensagem))
        relogio.agora += 0.1

    primeira_indisponivel = next(t for t, m in mensagens if m == "Câmera indisponível")
    assert primeira_indisponivel <= 3.0
    assert all(m == "Abrindo a câmera…" for t, m in mensagens if t < 2.8)


def test_camera_falsa_sem_quadros_fica_indisponivel():
    catraca = Catraca(CameraFalsa([]), DetectorFalso(None), relogio=RelogioFalso(0.1))

    assert catraca.passo().mensagem == "Câmera indisponível"
