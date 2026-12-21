"""Acesso à webcam (CMP-01).

A leitura roda numa thread própria e guarda o último quadro: a janela da catraca nunca trava esperando a
câmera, e o aviso de câmera indisponível sai em até 3 s, contando desde a abertura.
"""

import threading
import time
from collections.abc import Callable
from typing import Protocol

import cv2
import numpy as np

LARGURA = 1280
ALTURA = 720
# 2,8 s e não 3: com a espera de até 0,2 s por quadro novo, o aviso sai sempre dentro dos 3 s do REQ-02
SEM_QUADRO_MAXIMO_SEGUNDOS = 2.8
PAUSA_PARA_REABRIR_SEGUNDOS = 2.0
PAUSA_ENTRE_LEITURAS_FALHAS_SEGUNDOS = 0.01
ESPERA_QUADRO_NOVO_SEGUNDOS = 0.2
# Media Foundation é o padrão do Windows; DirectShow é a alternativa. Alternamos entre os dois a cada falha.
BACKENDS = (cv2.CAP_MSMF, cv2.CAP_DSHOW)


class CameraIndisponivel(Exception):
    pass


class AbrindoCamera(Exception):
    """Ainda não chegou o primeiro quadro, mas os 3 s não passaram."""


class Captura(Protocol):
    def isOpened(self) -> bool: ...
    def read(self) -> tuple[bool, np.ndarray | None]: ...
    def set(self, propriedade: int, valor: float) -> bool: ...
    def release(self) -> None: ...


def abrir_video_capture(indice: int, backend: int) -> Captura:
    return cv2.VideoCapture(indice, backend)


class Camera:
    def __init__(
        self,
        indice: int = 0,
        abrir_captura: Callable[[int, int], Captura] = abrir_video_capture,
        relogio: Callable[[], float] = time.monotonic,
        dormir: Callable[[float], None] = time.sleep,
        espera_quadro_novo: float = ESPERA_QUADRO_NOVO_SEGUNDOS,
    ):
        self._indice = indice
        self._abrir_captura = abrir_captura
        self._relogio = relogio
        self._dormir = dormir
        self._espera_quadro_novo = espera_quadro_novo
        self._backend = 0
        self._captura: Captura | None = None
        self._desde: float = relogio()  # início da tentativa atual ou hora do último quadro
        self._quadro: np.ndarray | None = None
        self._numero = 0
        self._numero_lido = 0
        self._novo = threading.Condition()
        self._parar = threading.Event()
        self._thread: threading.Thread | None = None

    # ---- lado da janela -------------------------------------------------------------------------------

    def ler(self) -> np.ndarray:
        """Devolve o quadro mais recente, esperando no máximo um instante por um quadro novo."""
        with self._novo:
            self._novo.wait_for(lambda: self._numero > self._numero_lido, timeout=self._espera_quadro_novo)
            sem_quadro_ha = self._relogio() - self._desde
            if sem_quadro_ha > SEM_QUADRO_MAXIMO_SEGUNDOS:
                raise CameraIndisponivel(f"a câmera {self._indice} não entrega imagem há {sem_quadro_ha:.0f} s")
            if self._quadro is None:
                raise AbrindoCamera()
            self._numero_lido = self._numero
            return self._quadro

    def situacao(self) -> str:
        """"ok" com quadro recente; senão "indisponivel". Não consome o quadro (para o /saude)."""
        with self._novo:
            recente = self._relogio() - self._desde <= SEM_QUADRO_MAXIMO_SEGUNDOS
            return "ok" if self._quadro is not None and recente else "indisponivel"

    def iniciar(self) -> None:
        self._thread = threading.Thread(target=self._laco, name="camera", daemon=True)
        self._thread.start()

    def fechar(self) -> None:
        self._parar.set()
        if self._thread is not None:
            self._thread.join(timeout=2)
        self._soltar()

    # ---- lado da thread da câmera ---------------------------------------------------------------------

    def _laco(self) -> None:
        while not self._parar.is_set():
            self.trabalhar()

    def trabalhar(self) -> None:
        """Um passo da thread: abre, lê um quadro ou desiste do backend atual. Público para os testes."""
        if self._captura is None:
            self._captura = self._abrir_backend_atual()
            if self._captura is None:
                self._proximo_backend()
                return
        ok, quadro = self._captura.read()
        if ok and quadro is not None:
            with self._novo:
                self._quadro = quadro
                self._numero += 1
                self._desde = self._relogio()
                self._novo.notify_all()
            return
        if self._relogio() - self._desde > SEM_QUADRO_MAXIMO_SEGUNDOS:
            self._soltar()
            self._proximo_backend()
        else:
            self._dormir(PAUSA_ENTRE_LEITURAS_FALHAS_SEGUNDOS)

    def _abrir_backend_atual(self) -> Captura | None:
        captura = self._abrir_captura(self._indice, BACKENDS[self._backend])
        if not captura.isOpened():
            captura.release()
            return None
        captura.set(cv2.CAP_PROP_FRAME_WIDTH, LARGURA)
        captura.set(cv2.CAP_PROP_FRAME_HEIGHT, ALTURA)
        return captura

    def _proximo_backend(self) -> None:
        self._backend = (self._backend + 1) % len(BACKENDS)
        self._dormir(PAUSA_PARA_REABRIR_SEGUNDOS)

    def _soltar(self) -> None:
        if self._captura is not None:
            self._captura.release()
            self._captura = None
