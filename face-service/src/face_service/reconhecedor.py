"""Vetor do rosto com o SFace (CMP-05). Na F3 só gera o vetor; o 1:N vem na F4."""

from pathlib import Path

import cv2
import numpy as np

from face_service.detector import Rosto
from face_service.modelos import PASTA_MODELOS

MODELO_SFACE = PASTA_MODELOS / "face_recognition_sface_2021dec.onnx"


class Vetorizador:
    def __init__(self, caminho_modelo: Path = MODELO_SFACE):
        if not caminho_modelo.exists():
            raise FileNotFoundError(f"modelo {caminho_modelo.name} ausente. Rode scripts/baixar_modelos.py")
        self._sface = cv2.FaceRecognizerSF.create(str(caminho_modelo), "")

    def __call__(self, quadro: np.ndarray, rosto: Rosto) -> np.ndarray:
        """Alinha pelos 5 pontos e devolve o vetor de 128 float32 com norma 1."""
        linha_yunet = np.array([*rosto.caixa, *(v for ponto in rosto.pontos for v in ponto), rosto.confianca],
                               dtype=np.float32)
        alinhado = self._sface.alignCrop(quadro, linha_yunet)
        vetor = self._sface.feature(alinhado).reshape(-1).astype(np.float32)
        return vetor / np.linalg.norm(vetor)
