"""Dublês de câmera e relógio para os testes (PJ-06: nunca a webcam real)."""

import numpy as np

from face_service.camera import CameraIndisponivel


class RelogioFalso:
    def __init__(self, passo: float = 0.0):
        self.agora = 0.0
        self.passo = passo

    def __call__(self) -> float:
        valor = self.agora
        self.agora += self.passo
        return valor


class CapturaFalsa:
    """Imita o cv2.VideoCapture: devolve os quadros da lista e depois falha."""

    def __init__(self, quadros: list[np.ndarray] | None = None, aberta: bool = True):
        self.quadros = list(quadros or [])
        self.aberta = aberta
        self.liberada = False

    def isOpened(self) -> bool:
        return self.aberta

    def read(self) -> tuple[bool, np.ndarray | None]:
        if self.quadros:
            return True, self.quadros.pop(0)
        return False, None

    def set(self, _propriedade: int, _valor: float) -> bool:
        return True

    def release(self) -> None:
        self.liberada = True


class CameraFalsa:
    """Imita a Camera do face_service: devolve quadros ou lança a exceção dada."""

    def __init__(self, quadros: list[np.ndarray] | None = None, erro: Exception | None = None):
        self.quadros = list(quadros or [])
        self.erro = erro

    def ler(self) -> np.ndarray:
        if self.erro is not None:
            raise self.erro
        if not self.quadros:
            raise CameraIndisponivel("câmera falsa sem quadros")
        return self.quadros.pop(0)

    def fechar(self) -> None:
        pass
