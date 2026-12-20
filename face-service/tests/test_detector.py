from pathlib import Path

import cv2
import numpy as np
import pytest

from face_service.detector import DetectorDeRosto, Rosto, maior_rosto

IMAGENS = Path(__file__).parent / "imagens"


def rosto_falso(altura: float) -> Rosto:
    return Rosto(caixa=(10.0, 10.0, altura * 0.8, altura), pontos=((0.0, 0.0),) * 5, confianca=0.95)


@pytest.fixture(scope="module")
def detector() -> DetectorDeRosto:
    return DetectorDeRosto()


def ler(nome: str) -> np.ndarray:
    imagem = cv2.imread(str(IMAGENS / nome))
    assert imagem is not None, f"imagem de teste ausente: {nome}"
    return imagem


def test_maior_rosto_escolhe_a_maior_area():
    pequeno, grande = rosto_falso(120), rosto_falso(250)

    assert maior_rosto([pequeno, grande]) is grande
    assert maior_rosto([grande, pequeno]) is grande


def test_maior_rosto_sem_rostos_devolve_none():
    assert maior_rosto([]) is None


def test_acha_um_rosto_com_confianca_e_pontos_dentro_da_caixa(detector):
    rostos = detector.detectar(ler("armstrong.jpg"))

    assert len(rostos) == 1
    rosto = rostos[0]
    x, y, largura, altura = rosto.caixa
    assert rosto.confianca >= 0.90
    assert 180 <= altura <= 240
    assert len(rosto.pontos) == 5
    for px, py in rosto.pontos:
        assert x <= px <= x + largura
        assert y <= py <= y + altura


def test_parede_lisa_nao_tem_rosto(detector):
    parede = np.full((720, 1280, 3), 128, dtype=np.uint8)

    assert detector.detectar(parede) == []
    assert detector.detectar_maior(parede) is None


def test_com_duas_pessoas_marca_so_a_mais_proxima(detector):
    perto = ler("armstrong.jpg")
    longe = cv2.resize(ler("jemison.jpg"), None, fx=0.6, fy=0.6)
    quadro = np.full((perto.shape[0], perto.shape[1] + longe.shape[1], 3), 255, dtype=np.uint8)
    quadro[:, : perto.shape[1]] = perto
    quadro[: longe.shape[0], perto.shape[1] :] = longe

    rostos = detector.detectar(quadro)
    escolhido = detector.detectar_maior(quadro)

    assert len(rostos) == 2
    assert escolhido.caixa[0] < perto.shape[1]
    assert escolhido.caixa[3] == max(r.caixa[3] for r in rostos)


def test_modelo_ausente_explica_o_que_fazer(tmp_path):
    with pytest.raises(FileNotFoundError, match="Rode scripts/baixar_modelos.py"):
        DetectorDeRosto(caminho_modelo=tmp_path / "nao-existe.onnx")
