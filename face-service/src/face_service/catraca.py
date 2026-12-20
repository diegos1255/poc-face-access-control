"""Janela "Catraca" (CMP-07). Até a F8 a decisão é local: identificou = LIBERADO, senão NEGADO."""

import logging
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
from face_service.reconhecedor import Identificacao
from face_service.texto import escrever

AZUL = (255, 0, 0)  # BGR
AMARELO = (0, 220, 255)
BRANCO = (255, 255, 255)
MSG_CAMERA_INDISPONIVEL = "Câmera indisponível"
MSG_ABRINDO_CAMERA = "Abrindo a câmera…"
VERDE_LIBERADO = (0x3E, 0x8E, 0x1B)  # #1B8E3E em BGR
VERMELHO_NEGADO = (0x28, 0x28, 0xC6)  # #C62828 em BGR
FAIXA_SEGUNDOS = 3.0
ALTURA_FAIXA = 80
LIBERADO = "LIBERADO"
NEGADO = "NEGADO"

log = logging.getLogger(__name__)


class FonteDeQuadros(Protocol):
    def ler(self) -> np.ndarray: ...


class Detector(Protocol):
    def detectar_maior(self, quadro: np.ndarray) -> Rosto | None: ...


@dataclass(frozen=True)
class Decisao:
    resultado: str  # LIBERADO ou NEGADO
    texto: str  # o que a faixa mostra, ex.: "LIBERADO — diego"
    aluno_id: str | None
    semelhanca: float


class Decisor(Protocol):
    def decidir(self, quadro: np.ndarray, rosto: Rosto) -> Decisao: ...


class Identificador(Protocol):
    def identificar(self, vetor: np.ndarray) -> Identificacao: ...


class DecisorLocal:
    """Decisão sem a access-api (F4 a F8): o nome que aparece é o apelido da pessoa de teste."""

    def __init__(
        self,
        vetorizar: Callable[[np.ndarray, Rosto], np.ndarray],
        reconhecedor: Identificador,
        apelidos: dict[str, str],
    ):
        self._vetorizar = vetorizar
        self._reconhecedor = reconhecedor
        self._apelidos = apelidos

    def decidir(self, quadro: np.ndarray, rosto: Rosto) -> Decisao:
        identificacao = self._reconhecedor.identificar(self._vetorizar(quadro, rosto))
        if identificacao.aluno_id is None:
            return Decisao(NEGADO, f"{NEGADO} — desconhecido", None, identificacao.semelhanca)
        nome = self._apelidos.get(identificacao.aluno_id, "aluno")
        return Decisao(LIBERADO, f"{LIBERADO} — {nome}", identificacao.aluno_id, identificacao.semelhanca)


@dataclass
class Tela:
    imagem: np.ndarray
    rosto: Rosto | None = None
    mensagem: str | None = None
    decisao: Decisao | None = None  # a da faixa na tela
    tempo_ms: int | None = None  # do quadro até a decisão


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
    def __init__(
        self,
        camera: FonteDeQuadros,
        detector: Detector,
        decisor: Decisor | None = None,
        relogio: Callable[[], float] = time.monotonic,
    ):
        self._camera = camera
        self._detector = detector
        self._decisor = decisor
        self._relogio = relogio
        self._contador = ContadorDeQuadros(relogio)
        self._faixa: Decisao | None = None
        self._faixa_ate = 0.0
        self._tempo_ms: int | None = None

    def passo(self) -> Tela:
        try:
            quadro = self._camera.ler().copy()  # a câmera pode devolver o mesmo quadro de novo; não desenhar em cima dele
        except AbrindoCamera:
            return Tela(tela_de_aviso(MSG_ABRINDO_CAMERA), mensagem=MSG_ABRINDO_CAMERA)
        except CameraIndisponivel:
            return Tela(tela_de_aviso(MSG_CAMERA_INDISPONIVEL), mensagem=MSG_CAMERA_INDISPONIVEL)
        inicio = self._relogio()
        rosto = self._detector.detectar_maior(quadro)
        if self._faixa is not None and inicio >= self._faixa_ate:
            self._faixa = None
        # enquanto a faixa está na tela, não decide de novo
        if rosto is not None and self._decisor is not None and self._faixa is None:
            self._decidir(quadro, rosto, inicio)
        if rosto is not None:
            desenhar_rosto(quadro, rosto)
        if self._faixa is not None:
            desenhar_faixa(quadro, self._faixa)
        # putText (sem acento) é bem mais rápido que o Pillow, e roda em todo quadro
        canto = f"{self._contador.marcar()} quadros/s"
        if self._tempo_ms is not None:
            canto += f"  decisao {self._tempo_ms} ms"
        cv2.putText(quadro, canto, (16, 36), cv2.FONT_HERSHEY_SIMPLEX, 0.9, AMARELO, 2)
        return Tela(quadro, rosto=rosto, decisao=self._faixa, tempo_ms=self._tempo_ms)

    def _decidir(self, quadro: np.ndarray, rosto: Rosto, inicio: float) -> None:
        decisao = self._decisor.decidir(quadro, rosto)
        fim = self._relogio()
        self._tempo_ms = round((fim - inicio) * 1000)
        self._faixa, self._faixa_ate = decisao, fim + FAIXA_SEGUNDOS
        # PJ-04: só id, resultado, semelhança e tempo; nunca nome nem apelido
        log.info(
            "passagem resultado=%s aluno_id=%s semelhanca=%.3f tempo_ms=%d",
            decisao.resultado, decisao.aluno_id, decisao.semelhanca, self._tempo_ms,
        )


def desenhar_rosto(imagem: np.ndarray, rosto: Rosto) -> None:
    x, y, largura, altura = (round(v) for v in rosto.caixa)
    cv2.rectangle(imagem, (x, y), (x + largura, y + altura), AZUL, 2)
    for px, py in rosto.pontos:
        cv2.circle(imagem, (round(px), round(py)), 3, AMARELO, -1)


def desenhar_faixa(imagem: np.ndarray, decisao: Decisao) -> None:
    faixa = imagem[-ALTURA_FAIXA:]  # o Pillow só converte a faixa, não o quadro inteiro
    faixa[:] = VERDE_LIBERADO if decisao.resultado == LIBERADO else VERMELHO_NEGADO
    escrever(faixa, decisao.texto, (24, 14), BRANCO, 44)


@lru_cache(maxsize=4)
def _aviso_pronto(mensagem: str) -> np.ndarray:
    imagem = np.zeros((ALTURA, LARGURA, 3), dtype=np.uint8)
    escrever(imagem, mensagem, (40, ALTURA // 2 - 30), BRANCO, 48)
    imagem.setflags(write=False)
    return imagem


def tela_de_aviso(mensagem: str) -> np.ndarray:
    """Tela preta com o aviso; desenhada uma vez só, porque é sempre igual."""
    return _aviso_pronto(mensagem)
