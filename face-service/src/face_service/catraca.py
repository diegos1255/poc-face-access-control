"""Janela "Catraca" (CMP-07). Sem `passagens`, a decisão é local (F4 a F8); com ela, vem da access-api (F9)."""

import logging
import time
from collections import deque
from collections.abc import Callable
from dataclasses import dataclass, replace
from functools import lru_cache
from typing import TYPE_CHECKING, Protocol

import cv2
import numpy as np

from face_service.cadastro import PainelDoCadastro, Progresso
from face_service.camera import ALTURA, LARGURA, AbrindoCamera, CameraIndisponivel
from face_service.detector import Rosto
from face_service.reconhecedor import Identificacao
from face_service.texto import escrever
from face_service.vivacidade import FRAUDE, REAL, SequenciaDeVivacidade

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
OK = "OK"
DESCONHECIDO = "DESCONHECIDO"
TEXTO_FRAUDE = f"{NEGADO} — foto ou tela detectada"
VERMELHO_TEXTO = (40, 40, 230)
VERDE_TEXTO = (60, 200, 60)
ALTURA_FAIXA_CADASTRO = 90

log = logging.getLogger(__name__)

if TYPE_CHECKING:
    from face_service.access_api import Passagens


class FonteDeQuadros(Protocol):
    def ler(self) -> np.ndarray: ...


class Detector(Protocol):
    def detectar_maior(self, quadro: np.ndarray) -> Rosto | None: ...


@dataclass(frozen=True)
class Decisao:
    resultado: str  # LIBERADO ou NEGADO
    texto: str  # o que a faixa mostra, ex.: "LIBERADO — diego"
    aluno_id: str | None
    semelhanca: float | None  # None quando nem chegou ao 1:N (fraude)
    motivo: str  # OK, DESCONHECIDO ou FRAUDE (os mesmos do POST /api/acessos)
    vivacidade: float | None = None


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
            return Decisao(NEGADO, f"{NEGADO} — desconhecido", None, identificacao.semelhanca, DESCONHECIDO)
        nome = self._apelidos.get(identificacao.aluno_id, "aluno")
        return Decisao(LIBERADO, f"{LIBERADO} — {nome}", identificacao.aluno_id, identificacao.semelhanca, OK)


@dataclass
class Tela:
    imagem: np.ndarray
    rosto: Rosto | None = None
    mensagem: str | None = None
    decisao: Decisao | None = None  # a da faixa na tela
    tempo_ms: int | None = None  # do quadro até a decisão
    cadastro: bool = False  # True enquanto um cadastro pela API está em andamento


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
        vivacidade: Callable[[np.ndarray, Rosto], float] | None = None,
        sequencia: SequenciaDeVivacidade | None = None,
        relogio: Callable[[], float] = time.monotonic,
        painel: PainelDoCadastro | None = None,
        passagens: "Passagens | None" = None,
    ):
        self._camera = camera
        self._painel = painel
        self._passagens = passagens
        self._detector = detector
        self._decisor = decisor
        self._vivacidade = vivacidade
        self._sequencia = sequencia or SequenciaDeVivacidade()
        self._inicio_tentativa: float | None = None  # primeiro quadro da tentativa atual (para o tempo)
        self._inicio_quadro = 0.0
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
        if self._painel is not None:
            ativo, progresso = self._painel.situacao()
            if ativo:  # cadastro pela API: mostra o progresso e não decide nem registra passagem
                self._recomecar_tentativa()
                self._faixa = None
                desenhar_progresso(quadro, progresso)
                return Tela(quadro, rosto=progresso.rosto if progresso else None, cadastro=True)
        inicio = self._relogio()
        self._inicio_quadro = inicio
        rosto = self._detector.detectar_maior(quadro)
        if self._faixa is not None and inicio >= self._faixa_ate:
            self._faixa = None
        if rosto is None:
            self._recomecar_tentativa()
        # enquanto a faixa está na tela, não decide de novo
        elif self._decisor is not None and self._faixa is None:
            if self._inicio_tentativa is None:
                self._inicio_tentativa = inicio
            self._tentar(quadro, rosto)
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

    def _tentar(self, quadro: np.ndarray, rosto: Rosto) -> None:
        """Sem vivacidade, decide no quadro. Com ela, só vai ao 1:N depois de N quadros reais seguidos."""
        if self._vivacidade is None:
            self._mostrar(self._decisor.decidir(quadro, rosto))
            return
        vivacidade = self._vivacidade(quadro, rosto)
        estado = self._sequencia.registrar(vivacidade)
        if estado == FRAUDE:
            self._mostrar(Decisao(NEGADO, TEXTO_FRAUDE, None, None, FRAUDE, vivacidade))
        elif estado == REAL:
            self._mostrar(replace(self._decisor.decidir(quadro, rosto), vivacidade=vivacidade))

    def _mostrar(self, decisao: Decisao) -> None:
        if self._passagens is not None:  # F9: quem decide é a access-api; o reconhecimento só informa
            resposta = self._passagens.registrar(decisao)
            decisao = replace(decisao, resultado=resposta.resultado, texto=resposta.texto, motivo=resposta.motivo)
        fim = self._relogio()
        # tempo_ms: desde o 1º quadro da tentativa (inclui esperar os quadros reais seguidos);
        # tempo_quadro_ms: só o quadro que decidiu (detecção, vivacidade e 1:N)
        self._tempo_ms = round((fim - self._inicio_tentativa) * 1000)
        tempo_quadro_ms = round((fim - self._inicio_quadro) * 1000)
        self._faixa, self._faixa_ate = decisao, fim + FAIXA_SEGUNDOS
        self._recomecar_tentativa()
        # PJ-04: só id, resultado, motivo, semelhança, vivacidade e tempo; nunca nome nem apelido
        log.info(
            "passagem resultado=%s motivo=%s aluno_id=%s semelhanca=%s vivacidade=%s tempo_ms=%d tempo_quadro_ms=%d",
            decisao.resultado, decisao.motivo, decisao.aluno_id,
            _tres_casas(decisao.semelhanca), _tres_casas(decisao.vivacidade), self._tempo_ms, tempo_quadro_ms,
        )

    def _recomecar_tentativa(self) -> None:
        self._inicio_tentativa = None
        self._sequencia.reiniciar()


def _tres_casas(valor: float | None) -> str:
    return "-" if valor is None else f"{valor:.3f}"


def desenhar_rosto(imagem: np.ndarray, rosto: Rosto) -> None:
    x, y, largura, altura = (round(v) for v in rosto.caixa)
    cv2.rectangle(imagem, (x, y), (x + largura, y + altura), AZUL, 2)
    for px, py in rosto.pontos:
        cv2.circle(imagem, (round(px), round(py)), 3, AMARELO, -1)


def desenhar_progresso(imagem: np.ndarray, progresso: Progresso | None) -> None:
    """Faixa de cima do cadastro: "Amostras n de 5" e o motivo da recusa (ou "ok, fique parado")."""
    if progresso is not None and progresso.rosto is not None:
        desenhar_rosto(imagem, progresso.rosto)
    faixa = imagem[:ALTURA_FAIXA_CADASTRO]  # o Pillow só converte a faixa do texto, não o quadro inteiro
    faixa[:] = faixa // 3
    if progresso is None:
        escrever(faixa, "Cadastro: olhe para a câmera", (16, 6), AMARELO, 32)
        return
    escrever(faixa, f"Cadastro: amostras {progresso.aprovadas} de {progresso.alvo}", (16, 6), AMARELO, 32)
    if progresso.qualidade.ok:
        escrever(faixa, "ok, fique parado", (16, 46), VERDE_TEXTO, 28)
    else:
        escrever(faixa, ", ".join(progresso.qualidade.motivos), (16, 46), VERMELHO_TEXTO, 28)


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
