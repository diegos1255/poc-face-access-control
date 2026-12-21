"""API do face-service (CMP-08, REQ-07): cadastro, exclusão e identificação do rosto por HTTP.

Só a access-api chama esta API, com o cabeçalho X-Service-Token (menos /saude). As imagens ficam só em memória
(PJ-01): o corpo de /identificar é lido com Request.stream(), nunca com UploadFile, que grava em disco.
"""

import hmac
import io
import logging
import sqlite3
import threading
import time
from collections.abc import Callable
from dataclasses import dataclass
from datetime import UTC, datetime
from typing import Protocol

import cv2
import numpy as np
import psycopg
from fastapi import APIRouter, Depends, FastAPI, Request
from fastapi.concurrency import run_in_threadpool
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse, Response
from PIL import Image
from starlette.exceptions import HTTPException as StarletteHTTPException

from face_service.cadastro import Amostragem, CadastroCancelado, PainelDoCadastro, QualidadeInsuficiente
from face_service.camera import CameraIndisponivel
from face_service.cripto import id_canonico
from face_service.detector import Rosto
from face_service.qualidade import Qualidade
from face_service.reconhecedor import Reconhecedor
from face_service.repositorio import BiometriaJaCadastrada, RepositorioDeVetores

TAMANHO_MAXIMO = 2 * 1024 * 1024
LADO_MAXIMO = 4096  # pixels: um PNG pequeno em bytes pode ter dimensões enormes
TIPOS_DE_IMAGEM = {"image/jpeg", "image/png"}
TOLERANCIA = 1e-6  # o limiar de vivacidade é inclusivo
OK, DESCONHECIDO, FRAUDE, SEM_ROSTO = "OK", "DESCONHECIDO", "FRAUDE", "SEM_ROSTO"

log = logging.getLogger(__name__)


class ErroDaApi(Exception):
    def __init__(self, status: int, codigo: str, mensagem: str, extras: dict | None = None):
        super().__init__(mensagem)
        self.status, self.codigo, self.mensagem = status, codigo, mensagem
        self.extras = extras or {}


class Camera(Protocol):
    def ler(self) -> np.ndarray: ...
    def situacao(self) -> str: ...


class Detector(Protocol):
    def detectar_maior(self, quadro: np.ndarray) -> Rosto | None: ...


@dataclass(frozen=True)
class Resultado:
    aluno_id: str | None
    semelhanca: float | None
    vivacidade: float | None
    motivo: str


class _DetectorSincronizado:
    """Os modelos do OpenCV e do ONNX não são seguros entre threads: um pedido por vez."""

    def __init__(self, detector: Detector, trava: threading.Lock):
        self._detector, self._trava = detector, trava

    def detectar_maior(self, quadro: np.ndarray) -> Rosto | None:
        with self._trava:
            return self._detector.detectar_maior(quadro)


def _sincronizado(funcao: Callable, trava: threading.Lock) -> Callable:
    def chamar(*args):
        with trava:
            return funcao(*args)

    return chamar


def aluno_id_da_rota(valor: str) -> str:
    try:
        return id_canonico(valor)
    except ValueError:
        raise ErroDaApi(400, "ID_INVALIDO", "o id do aluno precisa ser um UUID") from None


class ServicoDeRostos:
    """Regras da API, sem HTTP. Um cadastro por vez; a exclusão cancela o cadastro do mesmo id."""

    def __init__(
        self,
        camera: Camera,
        detector: Detector,
        avaliar: Callable[[np.ndarray, Rosto], Qualidade],
        vetorizar: Callable[[np.ndarray, Rosto], np.ndarray],
        vivacidade: Callable[[np.ndarray, Rosto], float],
        repositorio: RepositorioDeVetores,
        reconhecedor: Reconhecedor,
        limiar_vivacidade: float,
        relogio: Callable[[], float] = time.monotonic,
    ):
        modelos = threading.Lock()
        self._camera = camera
        self._detector = _DetectorSincronizado(detector, modelos)
        self._avaliar = _sincronizado(avaliar, modelos)
        self._vetorizar = _sincronizado(vetorizar, modelos)
        self._vivacidade = _sincronizado(vivacidade, modelos)
        self._repositorio = repositorio
        self._reconhecedor = reconhecedor
        self._limiar_vivacidade = limiar_vivacidade
        self._relogio = relogio
        self._cadastro = threading.Lock()  # só um cadastro por vez, sem fila
        self._dados = threading.Lock()  # banco + matriz em memória + cancelamentos
        self._cancelamentos: dict[str, threading.Event] = {}
        self.painel = PainelDoCadastro()  # a janela da catraca mostra o progresso e não decide
        self.recarregar()

    def recarregar(self) -> None:
        with self._dados:
            self._reconhecedor.carregar(self._repositorio.carregar())

    def cadastrar(self, aluno_id: str, substituir: bool) -> int:
        if not self._cadastro.acquire(blocking=False):
            raise ErroDaApi(409, "CADASTRO_EM_ANDAMENTO", "outro cadastro de rosto está em andamento")
        cancelar = threading.Event()
        try:
            with self._dados:
                if self._repositorio.tem(aluno_id) and not substituir:
                    raise BiometriaJaCadastrada(aluno_id)
                self._cancelamentos[aluno_id] = cancelar
            amostragem = Amostragem(
                self._camera, self._detector, self._avaliar, self._vetorizar, relogio=self._relogio,
                cancelar=cancelar, ao_ver=self.painel.atualizar,
            )
            self.painel.comecar()
            try:
                vetores = amostragem.executar()
            finally:
                self.painel.terminar()
            with self._dados:
                if cancelar.is_set():  # a exclusão chegou depois da última amostra
                    raise CadastroCancelado()
                outro = self._reconhecedor.rosto_de_outro(vetores, aluno_id)
                if outro is not None:  # REQ-16: nada do aluno foi apagado antes desta checagem
                    log.warning("cadastro recusado code=ROSTO_DE_OUTRO_ALUNO aluno_id=%s outro_aluno_id=%s "
                                "semelhanca=%.3f", aluno_id, outro.aluno_id, outro.semelhanca)
                    raise ErroDaApi(409, "ROSTO_DE_OUTRO_ALUNO", "Este rosto já está cadastrado para outro aluno.",
                                    {"outroAlunoId": outro.aluno_id})
                self._repositorio.gravar(aluno_id, vetores, substituir=substituir)
                self._reconhecedor.carregar(self._repositorio.carregar())
            log.info("cadastro aluno_id=%s amostras=%d", aluno_id, len(vetores))
            return len(vetores)
        finally:
            with self._dados:
                if self._cancelamentos.get(aluno_id) is cancelar:
                    del self._cancelamentos[aluno_id]
            self._cadastro.release()

    def cancelar_todos(self) -> None:
        """Ao encerrar a API: o cadastro em andamento termina com CADASTRO_CANCELADO."""
        with self._dados:
            for cancelar in self._cancelamentos.values():
                cancelar.set()

    def apagar(self, aluno_id: str) -> None:
        with self._dados:
            cancelar = self._cancelamentos.get(aluno_id)
            if cancelar is not None:
                cancelar.set()
            apagados = self._repositorio.apagar(aluno_id)
            self._reconhecedor.carregar(self._repositorio.carregar())
        log.info("exclusao aluno_id=%s vetores=%d cadastro_cancelado=%s", aluno_id, apagados, cancelar is not None)

    def identificar(self, imagem: bytes) -> Resultado:
        _conferir_dimensoes(imagem)
        quadro = cv2.imdecode(np.frombuffer(imagem, dtype=np.uint8), cv2.IMREAD_COLOR)
        if quadro is None:
            raise ErroDaApi(400, "IMAGEM_INVALIDA", "a imagem não pôde ser lida como JPEG ou PNG")
        rosto = self._detector.detectar_maior(quadro)
        if rosto is None:
            resultado = Resultado(None, None, None, SEM_ROSTO)
        else:
            vivacidade = float(self._vivacidade(quadro, rosto))
            if vivacidade < self._limiar_vivacidade - TOLERANCIA:
                resultado = Resultado(None, None, vivacidade, FRAUDE)
            else:
                identificacao = self._reconhecedor.identificar(self._vetorizar(quadro, rosto))
                motivo = OK if identificacao.aluno_id else DESCONHECIDO
                resultado = Resultado(identificacao.aluno_id, identificacao.semelhanca, vivacidade, motivo)
        log.info(
            "identificacao motivo=%s aluno_id=%s semelhanca=%s vivacidade=%s",
            resultado.motivo, resultado.aluno_id, _tres_casas(resultado.semelhanca), _tres_casas(resultado.vivacidade),
        )
        return resultado

    def saude(self) -> dict:
        with self._dados:
            alunos, vetores = self._repositorio.contagem()
        return {"camera": self._camera.situacao(), "alunos": alunos, "vetores": vetores}


def _conferir_dimensoes(imagem: bytes) -> None:
    """Lê só o cabeçalho (o Pillow não decodifica os pixels aqui) e recusa imagem acima de 4096 pixels de lado."""
    try:
        with Image.open(io.BytesIO(imagem)) as cabecalho:
            largura, altura = cabecalho.size
    except Image.DecompressionBombError:  # acima de ~178 milhões de pixels o Pillow recusa já no cabeçalho
        raise ErroDaApi(400, "IMAGEM_INVALIDA", f"imagem acima de {LADO_MAXIMO} pixels de lado") from None
    except (OSError, ValueError):  # bytes que não são imagem: o imdecode dá a mensagem certa logo depois
        return
    if max(largura, altura) > LADO_MAXIMO:
        raise ErroDaApi(400, "IMAGEM_INVALIDA", f"imagem acima de {LADO_MAXIMO} pixels de lado")


def _tres_casas(valor: float | None) -> str:
    return "-" if valor is None else f"{valor:.3f}"


def _erro(status: int, codigo: str, mensagem: str, campos: list[dict] | None = None,
          extras: dict | None = None) -> JSONResponse:
    return JSONResponse(
        status_code=status,
        content={
            "timestamp": datetime.now(UTC).isoformat(),
            "status": status,
            "code": codigo,
            "message": mensagem,
            "fieldErrors": campos or [],
            **(extras or {}),
        },
    )


async def _ler_imagem(request: Request) -> bytes:
    tipo = request.headers.get("content-type", "").split(";")[0].strip().lower()
    if tipo not in TIPOS_DE_IMAGEM:
        raise ErroDaApi(400, "IMAGEM_INVALIDA", "envie a imagem como image/jpeg ou image/png")
    declarado = request.headers.get("content-length", "")
    if declarado.isdigit() and int(declarado) > TAMANHO_MAXIMO:
        raise ErroDaApi(400, "IMAGEM_INVALIDA", "imagem acima de 2 MB")
    partes, total = [], 0
    async for parte in request.stream():  # só em memória, e para de ler ao passar do limite
        total += len(parte)
        if total > TAMANHO_MAXIMO:
            raise ErroDaApi(400, "IMAGEM_INVALIDA", "imagem acima de 2 MB")
        partes.append(parte)
    return b"".join(partes)


def criar_app(servico: ServicoDeRostos, token: str) -> FastAPI:
    if not token:
        raise ValueError("SERVICE_TOKEN vazio")
    esperado = token.encode()

    def conferir_token(request: Request) -> None:
        recebido = request.headers.get("x-service-token", "").encode()
        if not hmac.compare_digest(recebido, esperado):
            raise ErroDaApi(401, "TOKEN_INVALIDO", "cabeçalho X-Service-Token ausente ou inválido")

    app = FastAPI(title="face-service", docs_url=None, redoc_url=None, openapi_url=None)
    protegidas = APIRouter(dependencies=[Depends(conferir_token)])

    @protegidas.post("/rostos/{aluno_id}/cadastro", status_code=201)
    def cadastrar(aluno_id: str, substituir: bool = False) -> dict:
        canonico = aluno_id_da_rota(aluno_id)
        return {"alunoId": canonico, "amostras": servico.cadastrar(canonico, substituir)}

    @protegidas.delete("/rostos/{aluno_id}", status_code=204)
    def apagar(aluno_id: str) -> Response:
        servico.apagar(aluno_id_da_rota(aluno_id))
        return Response(status_code=204)

    @protegidas.post("/identificar")
    async def identificar(request: Request) -> dict:
        resultado = await run_in_threadpool(servico.identificar, await _ler_imagem(request))
        return {
            "alunoId": resultado.aluno_id,
            "semelhanca": resultado.semelhanca,
            "vivacidade": resultado.vivacidade,
            "motivo": resultado.motivo,
        }

    @app.get("/saude")
    def saude() -> dict:
        return servico.saude()

    app.include_router(protegidas)

    @app.exception_handler(ErroDaApi)
    async def erro_da_api(_request: Request, erro: ErroDaApi) -> JSONResponse:
        return _erro(erro.status, erro.codigo, erro.mensagem, extras=erro.extras)

    @app.exception_handler(BiometriaJaCadastrada)
    async def ja_cadastrada(_request: Request, _erro_: BiometriaJaCadastrada) -> JSONResponse:
        return _erro(409, "BIOMETRIA_JA_CADASTRADA", "o aluno já tem rosto cadastrado; use substituir=true")

    @app.exception_handler(CadastroCancelado)
    async def cancelado(_request: Request, _erro_: CadastroCancelado) -> JSONResponse:
        return _erro(409, "CADASTRO_CANCELADO", "o cadastro foi cancelado pela exclusão do aluno; nada foi gravado")

    @app.exception_handler(QualidadeInsuficiente)
    async def qualidade(_request: Request, erro: QualidadeInsuficiente) -> JSONResponse:
        return _erro(422, "QUALIDADE_INSUFICIENTE", "cadastro recusado: " + ", ".join(erro.motivos))

    @app.exception_handler(CameraIndisponivel)
    async def sem_camera(_request: Request, _erro_: CameraIndisponivel) -> JSONResponse:
        return _erro(503, "CAMERA_INDISPONIVEL", "câmera indisponível")

    @app.exception_handler(sqlite3.OperationalError)
    async def banco_ocupado(_request: Request, _erro_: sqlite3.OperationalError) -> JSONResponse:
        log.warning("banco de vetores ocupado ou inacessível")
        return _erro(503, "BANCO_OCUPADO", "banco de vetores ocupado: feche outros programas que usam o "
                                           "biometria.db e tente de novo; nada foi gravado")

    @app.exception_handler(psycopg.OperationalError)
    async def postgres_fora(_request: Request, _erro_: psycopg.OperationalError) -> JSONResponse:
        log.warning("banco de vetores (PostgreSQL) inacessível")
        return _erro(503, "BANCO_INDISPONIVEL", "banco de vetores fora do ar: confira o docker compose; "
                                                "nada foi gravado")

    @app.exception_handler(Exception)
    async def inesperado(_request: Request, erro: Exception) -> JSONResponse:
        log.error("erro inesperado na API: %s", type(erro).__name__)  # só o tipo (PJ-04)
        return _erro(500, "ERRO_INTERNO", "erro interno no face-service; tente de novo")

    @app.exception_handler(RequestValidationError)
    async def entrada_invalida(_request: Request, erro: RequestValidationError) -> JSONResponse:
        # nunca ecoa o valor recebido
        campos = [{"field": str(e["loc"][-1]), "message": "valor inválido"} for e in erro.errors()]
        return _erro(400, "ENTRADA_INVALIDA", "entrada inválida", campos)

    @app.exception_handler(StarletteHTTPException)
    async def http(_request: Request, erro: StarletteHTTPException) -> JSONResponse:
        codigos = {404: "NAO_ENCONTRADO", 405: "METODO_NAO_PERMITIDO"}
        return _erro(erro.status_code, codigos.get(erro.status_code, "ERRO"), "rota ou método inexistente")

    return app
