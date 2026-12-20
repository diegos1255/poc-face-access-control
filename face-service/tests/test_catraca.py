import logging

import numpy as np

from face_service.camera import AbrindoCamera, Camera, CameraIndisponivel
from face_service.catraca import (
    AZUL,
    VERDE_LIBERADO,
    VERMELHO_NEGADO,
    Catraca,
    ContadorDeQuadros,
    Decisao,
    DecisorLocal,
)
from face_service.detector import Rosto
from face_service.reconhecedor import Identificacao
from tests.falsos.camera_falsa import CameraFalsa, CapturaFalsa, RelogioFalso

QUADRO = np.zeros((720, 1280, 3), dtype=np.uint8)
ROSTO = Rosto(
    caixa=(100.0, 120.0, 160.0, 200.0),
    pontos=((150.0, 180.0), (210.0, 180.0), (180.0, 220.0), (155.0, 260.0), (205.0, 260.0)),
    confianca=0.97,
)


class DetectorFalso:
    def __init__(self, rosto: Rosto | None):
        self.rosto = rosto

    def detectar_maior(self, _quadro: np.ndarray) -> Rosto | None:
        return self.rosto


def test_camera_indisponivel_mostra_aviso_em_tela_preta():
    catraca = Catraca(CameraFalsa(erro=CameraIndisponivel()), DetectorFalso(None), relogio=RelogioFalso(0.1))

    tela = catraca.passo()

    assert tela.mensagem == "Câmera indisponível"
    assert tela.rosto is None
    assert tela.imagem.shape == (720, 1280, 3)


def test_desenha_retangulo_azul_no_rosto():
    catraca = Catraca(CameraFalsa([QUADRO.copy()]), DetectorFalso(ROSTO), relogio=RelogioFalso(0.1))

    tela = catraca.passo()

    assert tela.rosto is ROSTO
    assert tela.mensagem is None
    assert tuple(tela.imagem[120, 180]) == AZUL
    assert tuple(tela.imagem[200, 100]) == AZUL


def test_sem_rosto_nao_desenha_retangulo():
    catraca = Catraca(CameraFalsa([QUADRO.copy()]), DetectorFalso(None), relogio=RelogioFalso(0.1))

    tela = catraca.passo()

    assert tela.rosto is None
    assert tuple(tela.imagem[120, 180]) == (0, 0, 0)


def test_contador_de_quadros_por_segundo():
    relogio = RelogioFalso(1 / 30)
    contador = ContadorDeQuadros(relogio)

    for _ in range(31):
        fps = contador.marcar()

    assert 29 <= fps <= 31


def test_contador_comeca_em_zero():
    contador = ContadorDeQuadros(RelogioFalso(0.1))

    assert contador.marcar() == 0


def test_abrindo_a_camera_mostra_aviso_de_espera():
    catraca = Catraca(CameraFalsa(erro=AbrindoCamera()), DetectorFalso(None), relogio=RelogioFalso(0.1))

    assert catraca.passo().mensagem == "Abrindo a câmera…"


def test_camera_real_sem_quadros_mostra_indisponivel_em_ate_3_s_desde_a_abertura():
    relogio = RelogioFalso()
    camera = Camera(
        abrir_captura=lambda _i, _b: CapturaFalsa([]), relogio=relogio, dormir=lambda s: None, espera_quadro_novo=0
    )
    catraca = Catraca(camera, DetectorFalso(None), relogio=relogio)

    mensagens = []
    while relogio.agora <= 3.2:
        camera.trabalhar()
        mensagens.append((relogio.agora, catraca.passo().mensagem))
        relogio.agora += 0.1

    primeira_indisponivel = next(t for t, m in mensagens if m == "Câmera indisponível")
    assert primeira_indisponivel <= 3.0
    assert all(m == "Abrindo a câmera…" for t, m in mensagens if t < 2.8)


def test_camera_falsa_sem_quadros_fica_indisponivel():
    catraca = Catraca(CameraFalsa([]), DetectorFalso(None), relogio=RelogioFalso(0.1))

    assert catraca.passo().mensagem == "Câmera indisponível"


# ---- decisão local (F4, REQ-04) -------------------------------------------------------------------------

class DecisorFalso:
    def __init__(self, decisao: Decisao, relogio: RelogioFalso | None = None, leva: float = 0.0):
        self.decisao = decisao
        self.relogio = relogio
        self.leva = leva
        self.chamadas = 0

    def decidir(self, _quadro, _rosto) -> Decisao:
        self.chamadas += 1
        if self.relogio is not None:
            self.relogio.agora += self.leva
        return self.decisao


LIBERADO_DIEGO = Decisao(resultado="LIBERADO", texto="LIBERADO — diego", aluno_id="id-diego", semelhanca=0.81)


def catraca_com(decisor, rosto=ROSTO, relogio=None, quadros=20):
    relogio = relogio or RelogioFalso()
    camera = CameraFalsa([QUADRO.copy() for _ in range(quadros)])
    return Catraca(camera, DetectorFalso(rosto), decisor=decisor, relogio=relogio), relogio


def test_rosto_identificado_mostra_faixa_verde_com_o_nome_e_o_tempo():
    relogio = RelogioFalso()
    catraca, _ = catraca_com(DecisorFalso(LIBERADO_DIEGO, relogio, leva=0.08), relogio=relogio)

    tela = catraca.passo()

    assert tela.decisao is LIBERADO_DIEGO
    assert tela.tempo_ms == 80
    assert tuple(tela.imagem[-10, 10]) == VERDE_LIBERADO


def test_negado_mostra_faixa_vermelha():
    negado = Decisao(resultado="NEGADO", texto="NEGADO — desconhecido", aluno_id=None, semelhanca=0.2)
    catraca, _ = catraca_com(DecisorFalso(negado))

    tela = catraca.passo()

    assert tela.decisao is negado
    assert tuple(tela.imagem[-10, 10]) == VERMELHO_NEGADO


def test_faixa_fica_3_s_sem_decidir_de_novo_e_depois_decide():
    decisor = DecisorFalso(LIBERADO_DIEGO)
    catraca, relogio = catraca_com(decisor)

    catraca.passo()
    relogio.agora = 2.9
    tela = catraca.passo()
    assert decisor.chamadas == 1
    assert tela.decisao is LIBERADO_DIEGO

    relogio.agora = 3.1
    catraca.passo()
    assert decisor.chamadas == 2


def test_sem_rosto_nao_decide():
    decisor = DecisorFalso(LIBERADO_DIEGO)
    catraca, _ = catraca_com(decisor, rosto=None)

    tela = catraca.passo()

    assert decisor.chamadas == 0
    assert tela.decisao is None


def test_log_da_passagem_tem_id_e_tempo_mas_nunca_o_nome(caplog):
    relogio = RelogioFalso()
    catraca, _ = catraca_com(DecisorFalso(LIBERADO_DIEGO, relogio, leva=0.05), relogio=relogio)

    with caplog.at_level(logging.INFO, logger="face_service.catraca"):
        catraca.passo()

    assert "LIBERADO" in caplog.text
    assert "id-diego" in caplog.text
    assert "tempo_ms=50" in caplog.text
    assert "diego " not in caplog.text.replace("id-diego", "")


def test_decisor_local_libera_com_o_apelido():
    decisor = DecisorLocal(lambda _q, _r: VETOR, ReconhecedorFixo(Identificacao("id-1", 0.8123)), {"id-1": "diego"})

    decisao = decisor.decidir(QUADRO, ROSTO)

    assert decisao == Decisao("LIBERADO", "LIBERADO — diego", "id-1", 0.8123)


def test_decisor_local_nega_desconhecido():
    decisor = DecisorLocal(lambda _q, _r: VETOR, ReconhecedorFixo(Identificacao(None, 0.21)), {})

    assert decisor.decidir(QUADRO, ROSTO) == Decisao("NEGADO", "NEGADO — desconhecido", None, 0.21)


def test_decisor_local_sem_apelido_mostra_aluno():
    decisor = DecisorLocal(lambda _q, _r: VETOR, ReconhecedorFixo(Identificacao("id-1", 0.9)), {})

    assert decisor.decidir(QUADRO, ROSTO).texto == "LIBERADO — aluno"


VETOR = np.zeros(128, dtype=np.float32)


class ReconhecedorFixo:
    def __init__(self, identificacao: Identificacao):
        self.identificacao = identificacao

    def identificar(self, _vetor) -> Identificacao:
        return self.identificacao
