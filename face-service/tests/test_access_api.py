"""REQ-12 (lado do face-service): cliente da access-api, anti-repetição por evento e falha fechada."""

import io
import json
import logging
import urllib.error

import numpy as np

from face_service.access_api import ClienteAccessApi, Passagens
from face_service.catraca import Catraca, Decisao
from tests.falsos.camera_falsa import CameraFalsa, RelogioFalso
from tests.test_catraca import QUADRO, ROSTO, DecisorFalso, DetectorFalso

MARIA = "6b1f8f4e-2c1a-4a51-9d1e-0c9d5e7a1b23"
OK_MARIA = Decisao("LIBERADO", "LIBERADO — aluno", MARIA, 0.81, "OK", 0.97)
DESCONHECIDO = Decisao("NEGADO", "NEGADO — desconhecido", None, 0.2, "DESCONHECIDO", 0.95)
FRAUDE = Decisao("NEGADO", "NEGADO — foto ou tela detectada", None, None, "FRAUDE", 0.31)


class RespostaFalsa(io.BytesIO):
    def __enter__(self):
        return self

    def __exit__(self, *args):
        self.close()


class AbrirFalso:
    """Imita o urlopen: guarda os pedidos e devolve a resposta dada (ou lança o erro)."""

    def __init__(self, corpo: dict | None = None, erro: Exception | None = None):
        self.corpo = corpo or {"resultado": "LIBERADO", "motivo": "OK", "primeiroNome": "Maria"}
        self.erro = erro
        self.pedidos = []

    def __call__(self, pedido, timeout):
        self.pedidos.append((pedido, timeout))
        if self.erro is not None:
            raise self.erro
        return RespostaFalsa(json.dumps(self.corpo).encode())


def test_cliente_manda_o_token_o_json_e_espera_no_maximo_800_ms():
    abrir = AbrirFalso()
    cliente = ClienteAccessApi("http://127.0.0.1:8180", "token-x", abrir=abrir)

    resposta = cliente.registrar(OK_MARIA)

    pedido, timeout = abrir.pedidos[0]
    assert timeout == 0.8
    assert pedido.full_url == "http://127.0.0.1:8180/api/acessos"
    assert pedido.get_method() == "POST"
    assert pedido.get_header("X-service-token") == "token-x"
    assert json.loads(pedido.data) == {"alunoId": MARIA, "semelhanca": 0.81, "vivacidade": 0.97, "motivo": "OK"}
    assert resposta.texto == "LIBERADO — Maria"
    assert resposta.resultado == "LIBERADO"


def test_cliente_arredonda_para_3_casas_e_manda_nulos():
    abrir = AbrirFalso({"resultado": "NEGADO", "motivo": "FRAUDE", "primeiroNome": None})
    cliente = ClienteAccessApi("http://x", "t", abrir=abrir)

    cliente.registrar(Decisao("NEGADO", "", None, None, "FRAUDE", 0.31234))

    assert json.loads(abrir.pedidos[0][0].data) == {"alunoId": None, "semelhanca": None, "vivacidade": 0.312,
                                                     "motivo": "FRAUDE"}


def test_semelhanca_negativa_vai_como_zero_e_acima_de_1_como_1():
    abrir = AbrirFalso({"resultado": "NEGADO", "motivo": "DESCONHECIDO", "primeiroNome": None})
    cliente = ClienteAccessApi("http://x", "t", abrir=abrir)

    cliente.registrar(Decisao("NEGADO", "", None, -0.04, "DESCONHECIDO", 0.95))
    cliente.registrar(Decisao("LIBERADO", "", MARIA, 1.0000001, "OK", 1.2))

    corpos = [json.loads(p.data) for p, _ in abrir.pedidos]
    assert (corpos[0]["semelhanca"], corpos[1]["semelhanca"], corpos[1]["vivacidade"]) == (0.0, 1.0, 1.0)


def test_prazo_de_800_ms_vale_para_a_chamada_inteira():
    import threading

    solta = threading.Event()

    class AbrirQueTrava(AbrirFalso):
        def __call__(self, pedido, timeout):
            solta.wait(5)  # conexão aceita e resposta que não chega
            return super().__call__(pedido, timeout)

    cliente = ClienteAccessApi("http://x", "t", abrir=AbrirQueTrava(), timeout=0.05)
    try:
        assert cliente.registrar(OK_MARIA).texto == "NEGADO — sistema indisponível"
    finally:
        solta.set()


def test_motivos_viram_o_texto_da_faixa():
    casos = {
        "INADIMPLENTE": "NEGADO — mensalidade em atraso",
        "INATIVO": "NEGADO — aluno inativo",
        "EXCLUIDO": "NEGADO — aluno excluído",
        "SEM_CONSENTIMENTO": "NEGADO — sem consentimento",
        "SEM_BIOMETRIA": "NEGADO — biometria não cadastrada",
        "DESCONHECIDO": "NEGADO — desconhecido",
        "FRAUDE": "NEGADO — foto ou tela detectada",
    }
    for motivo, texto in casos.items():
        cliente = ClienteAccessApi("http://x", "t", abrir=AbrirFalso({"resultado": "NEGADO", "motivo": motivo,
                                                                      "primeiroNome": "Maria"}))
        assert cliente.registrar(OK_MARIA).texto == texto


def test_access_api_fora_vira_negado_sistema_indisponivel():
    for erro in (urllib.error.URLError("recusada"), TimeoutError(), urllib.error.HTTPError("u", 500, "x", {}, None)):
        cliente = ClienteAccessApi("http://x", "t", abrir=AbrirFalso(erro=erro))

        resposta = cliente.registrar(OK_MARIA)

        assert resposta.resultado == "NEGADO"
        assert resposta.texto == "NEGADO — sistema indisponível"
        assert resposta.falhou


def test_resposta_fora_do_formato_tambem_e_sistema_indisponivel():
    cliente = ClienteAccessApi("http://x", "t", abrir=AbrirFalso({"outra": "coisa"}))

    assert cliente.registrar(OK_MARIA).texto == "NEGADO — sistema indisponível"


def test_mesma_pessoa_em_menos_de_5_s_nao_gera_outro_post():
    abrir = AbrirFalso()
    relogio = RelogioFalso()
    passagens = Passagens(ClienteAccessApi("http://x", "t", abrir=abrir), relogio=relogio)

    relogio.agora = 0.0
    primeira = passagens.registrar(OK_MARIA)
    relogio.agora = 4.0
    repetida = passagens.registrar(OK_MARIA)
    relogio.agora = 6.0
    passagens.registrar(OK_MARIA)

    assert len(abrir.pedidos) == 2
    assert repetida.texto == primeira.texto == "LIBERADO — Maria"


def test_chave_e_o_motivo_quando_nao_ha_aluno():
    abrir = AbrirFalso({"resultado": "NEGADO", "motivo": "DESCONHECIDO", "primeiroNome": None})
    relogio = RelogioFalso()
    passagens = Passagens(ClienteAccessApi("http://x", "t", abrir=abrir), relogio=relogio)

    passagens.registrar(DESCONHECIDO)
    relogio.agora = 2.0
    passagens.registrar(DESCONHECIDO)  # o mesmo evento em menos de 5 s: sem POST
    relogio.agora = 3.0
    passagens.registrar(FRAUDE)  # outro evento: outro POST

    assert len(abrir.pedidos) == 2


def test_falha_nao_conta_como_evento_e_a_proxima_tenta_de_novo():
    abrir = AbrirFalso(erro=urllib.error.URLError("fora"))
    relogio = RelogioFalso()
    passagens = Passagens(ClienteAccessApi("http://x", "t", abrir=abrir), relogio=relogio)

    passagens.registrar(OK_MARIA)
    relogio.agora = 3.5
    passagens.registrar(OK_MARIA)

    assert len(abrir.pedidos) == 2


def test_desconhecido_por_4_s_a_15_quadros_por_segundo_gera_1_post(caplog):
    abrir = AbrirFalso({"resultado": "NEGADO", "motivo": "DESCONHECIDO", "primeiroNome": None})
    relogio = RelogioFalso()
    catraca = Catraca(CameraFalsa([QUADRO.copy() for _ in range(60)]), DetectorFalso(ROSTO),
                      decisor=DecisorFalso(DESCONHECIDO), relogio=relogio,
                      passagens=Passagens(ClienteAccessApi("http://x", "t", abrir=abrir), relogio=relogio))

    with caplog.at_level(logging.INFO, logger="face_service.catraca"):
        textos = set()
        for quadro in range(60):  # 4 s a 15 quadros por segundo
            relogio.agora = quadro / 15
            tela = catraca.passo()
            if tela.decisao is not None:
                textos.add(tela.decisao.texto)

    assert len(abrir.pedidos) == 1
    assert textos == {"NEGADO — desconhecido"}


def test_catraca_mostra_o_nome_que_veio_da_access_api_e_loga_sem_ele(caplog):
    relogio = RelogioFalso()
    abrir = AbrirFalso()
    catraca = Catraca(CameraFalsa([QUADRO.copy()]), DetectorFalso(ROSTO), decisor=DecisorFalso(OK_MARIA),
                      relogio=relogio, passagens=Passagens(ClienteAccessApi("http://x", "t", abrir=abrir), relogio))

    with caplog.at_level(logging.INFO, logger="face_service.catraca"):
        tela = catraca.passo()

    assert tela.decisao.texto == "LIBERADO — Maria"
    assert tuple(tela.imagem[-10, 10]) == (0x3E, 0x8E, 0x1B)
    assert "resultado=LIBERADO" in caplog.text
    assert MARIA in caplog.text
    assert "Maria" not in caplog.text.replace(MARIA, "")


def test_access_api_fora_mostra_faixa_vermelha_em_ate_1_s():
    relogio = RelogioFalso()

    class AbrirLento(AbrirFalso):
        def __call__(self, pedido, timeout):
            relogio.agora += timeout  # o urlopen desiste no prazo
            raise TimeoutError()

    catraca = Catraca(CameraFalsa([QUADRO.copy()]), DetectorFalso(ROSTO), decisor=DecisorFalso(OK_MARIA),
                      relogio=relogio,
                      passagens=Passagens(ClienteAccessApi("http://x", "t", abrir=AbrirLento()), relogio))

    tela = catraca.passo()

    assert tela.decisao.texto == "NEGADO — sistema indisponível"
    assert tela.tempo_ms <= 1000
    assert np.array_equal(tela.imagem[-10, 10], np.array((0x28, 0x28, 0xC6), dtype=np.uint8))
