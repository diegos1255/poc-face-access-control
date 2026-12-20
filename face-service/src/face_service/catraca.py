"""Janela "Catraca" (CMP-07). Na F2 ela só marca o maior rosto."""

import time
from collections import deque
from collections.abc import Callable
from dataclasses import dataclass
from functools import lru_cache
from typing import Protocol

import cv2
import numpy as np

from face_service.camera import ALTURA, LARGURA, AbrindoCamera, CameraIndisponivel
from face_service.detector import Rosto
from face_service.texto import escrever

AZUL = (255, 0, 0)  # BGR
AMARELO = (0, 220, 255)
BRANCO = (255, 255, 255)
MSG_CAMERA_INDISPONIVEL = "Câmera indisponível"
MSG_ABRINDO_CAMERA = "Abrindo a câmera…"


class FonteDeQuadros(Protocol):
    def ler(self) -> np.ndarray: ...


class Detector(Protocol):
    def detectar_maior(self, quadro: np.ndarray) -> Rosto | None: ...


@dataclass
class Tela:
    imagem: np.ndarray
    rosto: Rosto | None = None
    mensagem: str | None = None


class ContadorDeQuadros:
    """Quadros por segundo na última janela de 1 s."""

    def __init__(self, relogio: Callable[[], float] = time.monotonic):
        self._relogio = relogio
        self._marcas: deque[float] = deque()

    def marcar(self) -> int:
        agora = self._relogio()
        self._marcas.append(agora)
        while self._marcas and agora - self._marcas[0] > 1.0:
            self._marcas.popleft()
        return len(self._marcas) - 1


class Catraca:
    def __init__(self, camera: FonteDeQuadros, detector: Detector, relogio: Callable[[], float] = time.monotonic):
        self._camera = camera
        self._detector = detector
        self._contador = ContadorDeQuadros(relogio)

    def passo(self) -> Tela:
        try:
            quadro = self._camera.ler().copy()  # a câmera pode devolver o mesmo quadro de novo; não desenhar em cima dele
        except AbrindoCamera:
            return Tela(tela_de_aviso(MSG_ABRINDO_CAMERA), mensagem=MSG_ABRINDO_CAMERA)
        except CameraIndisponivel:
            return Tela(tela_de_aviso(MSG_CAMERA_INDISPONIVEL), mensagem=MSG_CAMERA_INDISPONIVEL)
        rosto = self._detector.detectar_maior(quadro)
        if rosto is not None:
            desenhar_rosto(quadro, rosto)
        # putText (sem acento) é bem mais rápido que o Pillow, e roda em todo quadro
        cv2.putText(quadro, f"{self._contador.marcar()} quadros/s", (16, 36), cv2.FONT_HERSHEY_SIMPLEX, 0.9, AMARELO, 2)
        return Tela(quadro, rosto=rosto)


def desenhar_rosto(imagem: np.ndarray, rosto: Rosto) -> None:
    x, y, largura, altura = (round(v) for v in rosto.caixa)
    cv2.rectangle(imagem, (x, y), (x + largura, y + altura), AZUL, 2)
    for px, py in rosto.pontos:
        cv2.circle(imagem, (round(px), round(py)), 3, AMARELO, -1)


@lru_cache(maxsize=4)
def _aviso_pronto(mensagem: str) -> np.ndarray:
    imagem = np.zeros((ALTURA, LARGURA, 3), dtype=np.uint8)
    escrever(imagem, mensagem, (40, ALTURA // 2 - 30), BRANCO, 48)
    imagem.setflags(write=False)
    return imagem


def tela_de_aviso(mensagem: str) -> np.ndarray:
    """Tela preta com o aviso; desenhada uma vez só, porque é sempre igual."""
    return _aviso_pronto(mensagem)
