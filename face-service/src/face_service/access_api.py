"""Cliente da access-api (CMP-07, a partir da F9): a decisão da catraca vem de POST /api/acessos.

Falha fechada: sem resposta em 800 ms, ou com resposta fora do formato, a faixa é "NEGADO — sistema indisponível".
Anti-repetição por evento: chave = alunoId com OK, senão o motivo; o mesmo evento em menos de 5 s não gera outro POST
e a janela mostra de novo a decisão anterior.
"""

import concurrent.futures
import json
import logging
import time
import urllib.error
import urllib.request
from collections.abc import Callable
from dataclasses import dataclass

from face_service.catraca import LIBERADO, NEGADO, Decisao

TIMEOUT_SEGUNDOS = 0.8
JANELA_DE_REPETICAO = 5.0
SISTEMA_INDISPONIVEL = f"{NEGADO} — sistema indisponível"
TEXTO_DO_MOTIVO = {
    "DESCONHECIDO": "desconhecido",
    "FRAUDE": "foto ou tela detectada",
    "INADIMPLENTE": "mensalidade em atraso",
    "INATIVO": "aluno inativo",
    "EXCLUIDO": "aluno excluído",
    "SEM_CONSENTIMENTO": "sem consentimento",
    "SEM_BIOMETRIA": "biometria não cadastrada",
}

log = logging.getLogger(__name__)


@dataclass(frozen=True)
class RespostaDaCatraca:
    resultado: str
    motivo: str
    texto: str
    falhou: bool = False


INDISPONIVEL = RespostaDaCatraca(NEGADO, "SISTEMA_INDISPONIVEL", SISTEMA_INDISPONIVEL, falhou=True)


def _tres_casas(valor: float | None) -> float | None:
    """A access-api aceita 0..1; o cosseno do SFace vai de -1 a 1 (entre pessoas diferentes sai negativo)."""
    return None if valor is None else round(min(max(float(valor), 0.0), 1.0), 3)


class ClienteAccessApi:
    def __init__(self, url: str, token: str, abrir: Callable = urllib.request.urlopen,
                 timeout: float = TIMEOUT_SEGUNDOS):
        self._url = url.rstrip("/") + "/api/acessos"
        self._token = token
        self._abrir = abrir
        self._timeout = timeout
        # prazo da chamada inteira (o timeout do urlopen vale por operação de socket)
        self._executor = concurrent.futures.ThreadPoolExecutor(max_workers=2, thread_name_prefix="access-api")

    def registrar(self, decisao: Decisao) -> RespostaDaCatraca:
        corpo = json.dumps({
            "alunoId": decisao.aluno_id,
            "semelhanca": _tres_casas(decisao.semelhanca),
            "vivacidade": _tres_casas(decisao.vivacidade),
            "motivo": decisao.motivo,
        }).encode()
        pedido = urllib.request.Request(self._url, data=corpo, method="POST", headers={
            "Content-Type": "application/json", "X-Service-Token": self._token})
        try:
            dados = self._executor.submit(self._enviar, pedido).result(timeout=self._timeout)
            return _traduzir(dados["resultado"], dados["motivo"], dados.get("primeiroNome"))
        except (urllib.error.URLError, OSError, TimeoutError, concurrent.futures.TimeoutError, ValueError, KeyError,
                TypeError) as erro:
            # PJ-04: só o tipo do erro
            log.warning("access-api sem resposta valida: %s", type(erro).__name__)
            return INDISPONIVEL


    def _enviar(self, pedido: urllib.request.Request) -> dict:
        with self._abrir(pedido, timeout=self._timeout) as resposta:
            return json.loads(resposta.read())


def _traduzir(resultado: str, motivo: str, primeiro_nome: str | None) -> RespostaDaCatraca:
    if resultado == LIBERADO:
        return RespostaDaCatraca(LIBERADO, motivo, f"{LIBERADO} — {primeiro_nome or 'aluno'}")
    if resultado != NEGADO:
        raise ValueError("resultado desconhecido")
    return RespostaDaCatraca(NEGADO, motivo, f"{NEGADO} — {TEXTO_DO_MOTIVO.get(motivo, motivo.lower())}")


class Passagens:
    """Anti-repetição por evento na frente do cliente."""

    def __init__(self, cliente: ClienteAccessApi, relogio: Callable[[], float] = time.monotonic):
        self._cliente = cliente
        self._relogio = relogio
        self._ultimo: tuple[str, float, RespostaDaCatraca] | None = None  # chave, quando, resposta

    def registrar(self, decisao: Decisao) -> RespostaDaCatraca:
        chave = decisao.aluno_id if decisao.motivo == "OK" and decisao.aluno_id else decisao.motivo
        agora = self._relogio()
        if self._ultimo is not None:
            ultima_chave, quando, resposta = self._ultimo
            if ultima_chave == chave and agora - quando < JANELA_DE_REPETICAO:
                return resposta
        resposta = self._cliente.registrar(decisao)
        if not resposta.falhou:  # falha não conta como evento: a próxima tentativa chama de novo
            self._ultimo = (chave, agora, resposta)
        return resposta
