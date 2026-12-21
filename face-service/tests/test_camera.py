import cv2
import numpy as np
import pytest

from face_service.camera import AbrindoCamera, Camera, CameraIndisponivel
from tests.falsos.camera_falsa import CapturaFalsa, RelogioFalso

QUADRO = np.zeros((720, 1280, 3), dtype=np.uint8)


class DormirFalso:
    def __init__(self, relogio: RelogioFalso):
        self.relogio = relogio
        self.pausas: list[float] = []

    def __call__(self, segundos: float) -> None:
        self.pausas.append(segundos)
        self.relogio.agora += segundos


def montar(capturas: dict[int, list[CapturaFalsa]], relogio: RelogioFalso | None = None):
    relogio = relogio or RelogioFalso()
    abertas: list[int] = []

    def abrir(_indice: int, backend: int) -> CapturaFalsa:
        abertas.append(backend)
        return capturas[backend].pop(0)

    dormir = DormirFalso(relogio)
    camera = Camera(abrir_captura=abrir, relogio=relogio, dormir=dormir, espera_quadro_novo=0)
    return camera, relogio, dormir, abertas


def test_le_o_quadro_entregue_pela_thread():
    camera, _, _, _ = montar({cv2.CAP_MSMF: [CapturaFalsa([QUADRO])]})

    camera.trabalhar()

    assert camera.ler() is QUADRO


def test_antes_do_primeiro_quadro_e_dentro_dos_3_s_avisa_que_esta_abrindo():
    camera, relogio, _, _ = montar({cv2.CAP_MSMF: [CapturaFalsa([])]})
    relogio.agora = 2.7

    with pytest.raises(AbrindoCamera):
        camera.ler()


def test_sem_quadro_desde_a_abertura_fica_indisponivel_depois_de_3_s():
    camera, relogio, _, _ = montar({cv2.CAP_MSMF: [CapturaFalsa([])]})
    relogio.agora = 3.1

    with pytest.raises(CameraIndisponivel):
        camera.ler()


def test_ultimo_quadro_com_mais_de_3_s_fica_indisponivel():
    camera, relogio, _, _ = montar({cv2.CAP_MSMF: [CapturaFalsa([QUADRO])]})
    camera.trabalhar()
    relogio.agora += 3.1

    with pytest.raises(CameraIndisponivel):
        camera.ler()


def test_media_foundation_nao_abre_e_tenta_directshow_depois_de_uma_pausa():
    msmf = CapturaFalsa(aberta=False)
    camera, _, dormir, abertas = montar({cv2.CAP_MSMF: [msmf], cv2.CAP_DSHOW: [CapturaFalsa([QUADRO])]})

    camera.trabalhar()
    camera.trabalhar()

    assert abertas == [cv2.CAP_MSMF, cv2.CAP_DSHOW]
    assert msmf.liberada
    assert dormir.pausas == [2.0]
    assert camera.ler() is QUADRO


def test_media_foundation_abre_mas_nao_le_e_troca_para_directshow():
    msmf = CapturaFalsa([])
    camera, _, dormir, abertas = montar({cv2.CAP_MSMF: [msmf], cv2.CAP_DSHOW: [CapturaFalsa([QUADRO])]})

    while cv2.CAP_DSHOW not in abertas:
        camera.trabalhar()
    camera.trabalhar()

    assert msmf.liberada
    assert 0.01 in dormir.pausas  # pausa curta entre leituras que falham, sem girar a CPU
    assert camera.ler() is QUADRO


def test_nenhum_backend_abre_e_reabre_com_pausa_alternando():
    capturas = {
        cv2.CAP_MSMF: [CapturaFalsa(aberta=False), CapturaFalsa(aberta=False)],
        cv2.CAP_DSHOW: [CapturaFalsa(aberta=False)],
    }
    camera, _, dormir, abertas = montar(capturas)

    for _ in range(3):
        camera.trabalhar()

    assert abertas == [cv2.CAP_MSMF, cv2.CAP_DSHOW, cv2.CAP_MSMF]
    assert dormir.pausas == [2.0, 2.0, 2.0]
    with pytest.raises(CameraIndisponivel):
        camera.ler()


def test_situacao_ok_com_quadro_recente_sem_consumir_o_quadro():
    camera, _, _, _ = montar({cv2.CAP_MSMF: [CapturaFalsa([QUADRO])]})
    camera.trabalhar()

    assert camera.situacao() == "ok"
    assert camera.ler() is QUADRO  # o /saude não roubou o quadro da janela


def test_situacao_indisponivel_antes_do_primeiro_quadro_e_com_quadro_velho():
    camera, relogio, _, _ = montar({cv2.CAP_MSMF: [CapturaFalsa([QUADRO])]})
    assert camera.situacao() == "indisponivel"

    camera.trabalhar()
    relogio.agora += 3.1

    assert camera.situacao() == "indisponivel"
