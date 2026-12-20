from pathlib import Path

import cv2
import numpy as np
import pytest

from face_service.detector import DetectorDeRosto
from face_service.reconhecedor import Vetorizador

IMAGENS = Path(__file__).parent / "imagens"


@pytest.fixture(scope="module")
def vetorizador() -> Vetorizador:
    return Vetorizador()


def test_gera_vetor_de_128_float32_normalizado(vetorizador):
    imagem = cv2.imread(str(IMAGENS / "armstrong.jpg"))
    rosto = DetectorDeRosto().detectar_maior(imagem)

    vetor = vetorizador(imagem, rosto)

    assert vetor.dtype == np.float32
    assert vetor.shape == (128,)
    assert len(vetor.tobytes()) == 512
    assert np.linalg.norm(vetor) == pytest.approx(1.0, abs=1e-5)


def test_mesma_foto_da_o_mesmo_vetor_e_pessoas_diferentes_nao(vetorizador):
    detector = DetectorDeRosto()
    armstrong = cv2.imread(str(IMAGENS / "armstrong.jpg"))
    jemison = cv2.imread(str(IMAGENS / "jemison.jpg"))

    a1 = vetorizador(armstrong, detector.detectar_maior(armstrong))
    a2 = vetorizador(armstrong, detector.detectar_maior(armstrong))
    j = vetorizador(jemison, detector.detectar_maior(jemison))

    assert float(a1 @ a2) == pytest.approx(1.0, abs=1e-5)
    assert float(a1 @ j) < 0.363


def test_modelo_ausente_explica_o_que_fazer(tmp_path):
    with pytest.raises(FileNotFoundError, match="Rode scripts/baixar_modelos.py"):
        Vetorizador(caminho_modelo=tmp_path / "nao-existe.onnx")
