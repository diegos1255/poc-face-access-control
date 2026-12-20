"""Detecção de rosto com o YuNet (CMP-02)."""

from collections.abc import Sequence
from dataclasses import dataclass
from pathlib import Path

import cv2
import numpy as np

from face_service.modelos import PASTA_MODELOS

MODELO_YUNET = PASTA_MODELOS / "face_detection_yunet_2023mar.onnx"
CONFIANCA_MINIMA = 0.90

Ponto = tuple[float, float]


@dataclass(frozen=True)
class Rosto:
    caixa: tuple[float, float, float, float]  # x, y, largura, altura
    pontos: tuple[Ponto, ...]  # olho direito, olho esquerdo, nariz, boca direita, boca esquerda
    confianca: float

    @property
    def area(self) -> float:
        return self.caixa[2] * self.caixa[3]


def maior_rosto(rostos: Sequence[Rosto]) -> Rosto | None:
    return max(rostos, key=lambda rosto: rosto.area, default=None)


class DetectorDeRosto:
    def __init__(self, caminho_modelo: Path = MODELO_YUNET, confianca_minima: float = CONFIANCA_MINIMA):
        if not caminho_modelo.exists():
            raise FileNotFoundError(f"modelo {caminho_modelo.name} ausente. Rode scripts/baixar_modelos.py")
        self._yunet = cv2.FaceDetectorYN.create(str(caminho_modelo), "", (320, 320), confianca_minima)

    def detectar(self, quadro: np.ndarray) -> list[Rosto]:
        altura, largura = quadro.shape[:2]
        self._yunet.setInputSize((largura, altura))
        _, linhas = self._yunet.detect(quadro)
        if linhas is None:
            return []
        return [self._para_rosto(linha) for linha in linhas]

    def detectar_maior(self, quadro: np.ndarray) -> Rosto | None:
        return maior_rosto(self.detectar(quadro))

    @staticmethod
    def _para_rosto(linha: np.ndarray) -> Rosto:
        # saída do YuNet: x, y, w, h, 5 pares (x, y) de pontos e a confiança
        valores = [float(v) for v in linha]
        pontos = tuple((valores[i], valores[i + 1]) for i in range(4, 14, 2))
        return Rosto(caixa=(valores[0], valores[1], valores[2], valores[3]), pontos=pontos, confianca=valores[14])
