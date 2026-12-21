"""API do face-service (REQ-07), com câmera, detector e modelos falsos (PJ-06)."""

import os
import tempfile
import threading
import time

import cv2
import numpy as np
import pytest
from fastapi.testclient import TestClient

from face_service.api import ServicoDeRostos, criar_app
from face_service.camera import CameraIndisponivel
from face_service.cripto import CifradorDeVetor
from face_service.qualidade import Qualidade
from face_service.reconhecedor import Reconhecedor
from face_service.repositorio import RepositorioDeVetores
from tests.falsos.camera_falsa import RelogioFalso
from tests.test_catraca import ROSTO, DetectorFalso

TOKEN = "token-de-teste"
CABECALHO = {"X-Service-Token": TOKEN}
ALUNO = "9b1e6c1a-0000-4000-8000-000000000001"
OUTRO = "9b1e6c1a-0000-4000-8000-000000000002"
QUADRO = np.zeros((480, 640, 3), dtype=np.uint8)


def vetor_do_rosto(semente: int) -> np.ndarray:
    vetor = np.random.default_rng(semente).standard_normal(128).astype(np.float32)
    return vetor / np.linalg.norm(vetor)


class CameraDeTeste:
    """Quadros pretos sem fim; com `liberar`, a leitura espera o teste mandar seguir."""

    def __init__(self, erro: Exception | None = None, liberar: threading.Event | None = None):
        self.erro = erro
        self.liberar = liberar
        self.comecou = threading.Event()

    def ler(self) -> np.ndarray:
        self.comecou.set()
        if self.liberar is not None:
            assert self.liberar.wait(5), "o teste não liberou a câmera"
        if self.erro is not None:
            raise self.erro
        return QUADRO.copy()

    def situacao(self) -> str:
        return "indisponivel" if self.erro is not None else "ok"


class VetorizadorFixo:
    """Devolve sempre o vetor da vez: o teste troca `semente` para simular outra pessoa."""

    def __init__(self, semente: int = 1):
        self.semente = semente

    def __call__(self, _quadro: np.ndarray, _rosto) -> np.ndarray:
        return vetor_do_rosto(self.semente)


@pytest.fixture
def montar(tmp_path):
    criados = []

    def _montar(camera=None, detector=None, vivacidade=0.95, vetorizar=None):
        repositorio = RepositorioDeVetores(tmp_path / "biometria.db", CifradorDeVetor(os.urandom(32)))
        servico = ServicoDeRostos(
            camera=camera or CameraDeTeste(),
            detector=detector or DetectorFalso(ROSTO),
            avaliar=lambda _q, _r: Qualidade(ok=True, motivos=()),
            vetorizar=vetorizar or VetorizadorFixo(),
            vivacidade=lambda _q, _r: vivacidade,
            repositorio=repositorio,
            reconhecedor=Reconhecedor(limiar=0.363),
            limiar_vivacidade=0.80,
            relogio=RelogioFalso(passo=0.5),
        )
        cliente = TestClient(criar_app(servico, TOKEN))
        criados.append(repositorio)
        return cliente, servico, repositorio

    yield _montar
    for repositorio in criados:
        repositorio.fechar()


def png(quadro: np.ndarray = QUADRO) -> bytes:
    return cv2.imencode(".png", quadro)[1].tobytes()


def identificar(cliente: TestClient, corpo: bytes | None = None, tipo: str = "image/png"):
    return cliente.post("/identificar", content=png() if corpo is None else corpo,
                        headers={**CABECALHO, "Content-Type": tipo})


def conferir_erro(resposta, status: int, codigo: str) -> dict:
    assert resposta.status_code == status, resposta.text
    corpo = resposta.json()
    assert corpo["status"] == status
    assert corpo["code"] == codigo
    assert {"timestamp", "message", "fieldErrors"} <= corpo.keys()
    return corpo


# ---- token e id ---------------------------------------------------------------------------------------

@pytest.mark.parametrize("cabecalho", [{}, {"X-Service-Token": "errado"}])
def test_sem_token_ou_com_token_errado_responde_401(montar, cabecalho):
    cliente, _, _ = montar()

    conferir_erro(cliente.delete(f"/rostos/{ALUNO}", headers=cabecalho), 401, "TOKEN_INVALIDO")
    conferir_erro(cliente.post("/identificar", content=png(), headers=cabecalho), 401, "TOKEN_INVALIDO")
    conferir_erro(cliente.post(f"/rostos/{ALUNO}/cadastro", headers=cabecalho), 401, "TOKEN_INVALIDO")


def test_saude_nao_pede_token_e_conta_alunos_e_vetores(montar):
    cliente, _, repositorio = montar()
    repositorio.gravar(ALUNO, [vetor_do_rosto(1)] * 5)
    repositorio.gravar(OUTRO, [vetor_do_rosto(2)] * 3)

    resposta = cliente.get("/saude")

    assert resposta.status_code == 200
    assert resposta.json() == {"camera": "ok", "alunos": 2, "vetores": 8}


def test_saude_com_camera_indisponivel(montar):
    cliente, _, _ = montar(camera=CameraDeTeste(erro=CameraIndisponivel()))

    assert cliente.get("/saude").json()["camera"] == "indisponivel"


@pytest.mark.parametrize("rota", ["post-cadastro", "delete"])
def test_id_que_nao_e_uuid_responde_400(montar, rota):
    cliente, _, _ = montar()

    if rota == "delete":
        resposta = cliente.delete("/rostos/diego", headers=CABECALHO)
    else:
        resposta = cliente.post("/rostos/diego/cadastro", headers=CABECALHO)

    conferir_erro(resposta, 400, "ID_INVALIDO")


def test_id_em_maiusculas_e_gravado_e_identificado_em_minusculas(montar):
    cliente, _, repositorio = montar()

    resposta = cliente.post(f"/rostos/{ALUNO.upper()}/cadastro", headers=CABECALHO)

    assert resposta.status_code == 201
    assert resposta.json() == {"alunoId": ALUNO, "amostras": 5}
    assert repositorio.tem(ALUNO)
    assert [aluno_id for aluno_id, _ in repositorio.carregar()] == [ALUNO] * 5  # decifrou com o id minúsculo
    identificacao = identificar(cliente).json()
    assert identificacao["alunoId"] == ALUNO
    assert identificacao["motivo"] == "OK"
    assert identificacao["semelhanca"] == pytest.approx(1.0, abs=1e-5)
    assert identificacao["vivacidade"] == pytest.approx(0.95)


# ---- cadastro -----------------------------------------------------------------------------------------

def test_cadastro_repetido_sem_substituir_responde_409_e_com_substituir_troca(montar):
    vetorizar = VetorizadorFixo(semente=1)
    cliente, _, repositorio = montar(vetorizar=vetorizar)
    assert cliente.post(f"/rostos/{ALUNO}/cadastro", headers=CABECALHO).status_code == 201

    vetorizar.semente = 2
    conferir_erro(cliente.post(f"/rostos/{ALUNO}/cadastro", headers=CABECALHO), 409, "BIOMETRIA_JA_CADASTRADA")
    assert identificar(cliente).json()["alunoId"] is None  # continua com os vetores antigos (semente 1)

    resposta = cliente.post(f"/rostos/{ALUNO}/cadastro?substituir=true", headers=CABECALHO)

    assert resposta.status_code == 201
    assert len(repositorio.carregar()) == 5
    assert identificar(cliente).json()["alunoId"] == ALUNO


def test_rosto_de_outro_aluno_responde_409_com_o_outro_id_e_nao_grava(montar, caplog):
    import logging

    cliente, _, repositorio = montar(vetorizar=VetorizadorFixo(semente=1))
    assert cliente.post(f"/rostos/{OUTRO}/cadastro", headers=CABECALHO).status_code == 201

    with caplog.at_level(logging.INFO, logger="face_service.api"):
        resposta = cliente.post(f"/rostos/{ALUNO}/cadastro", headers=CABECALHO)

    corpo = conferir_erro(resposta, 409, "ROSTO_DE_OUTRO_ALUNO")
    assert corpo["message"] == "Este rosto já está cadastrado para outro aluno."
    assert corpo["outroAlunoId"] == OUTRO
    assert repositorio.tem(ALUNO) is False
    assert f"aluno_id={ALUNO}" in caplog.text
    assert f"outro_aluno_id={OUTRO}" in caplog.text
    assert "ROSTO_DE_OUTRO_ALUNO" in caplog.text


def test_substituir_com_rosto_de_outro_aluno_mantem_os_vetores_antigos(montar):
    vetorizar = VetorizadorFixo(semente=1)
    cliente, _, repositorio = montar(vetorizar=vetorizar)
    assert cliente.post(f"/rostos/{OUTRO}/cadastro", headers=CABECALHO).status_code == 201
    vetorizar.semente = 2
    assert cliente.post(f"/rostos/{ALUNO}/cadastro", headers=CABECALHO).status_code == 201
    vetorizar.semente = 1

    resposta = cliente.post(f"/rostos/{ALUNO}/cadastro?substituir=true", headers=CABECALHO)

    conferir_erro(resposta, 409, "ROSTO_DE_OUTRO_ALUNO")
    assert sum(1 for aluno_id, _ in repositorio.carregar() if aluno_id == ALUNO) == 5
    vetorizar.semente = 2
    assert identificar(cliente).json()["alunoId"] == ALUNO  # os 5 vetores antigos continuam valendo


def test_cadastrar_de_novo_o_proprio_rosto_com_substituir_grava(montar):
    cliente, _, _ = montar(vetorizar=VetorizadorFixo(semente=1))
    assert cliente.post(f"/rostos/{ALUNO}/cadastro", headers=CABECALHO).status_code == 201

    assert cliente.post(f"/rostos/{ALUNO}/cadastro?substituir=true", headers=CABECALHO).status_code == 201


def test_cadastro_com_camera_indisponivel_responde_503(montar):
    cliente, _, repositorio = montar(camera=CameraDeTeste(erro=CameraIndisponivel()))

    conferir_erro(cliente.post(f"/rostos/{ALUNO}/cadastro", headers=CABECALHO), 503, "CAMERA_INDISPONIVEL")
    assert not repositorio.tem(ALUNO)


def test_cadastro_sem_rosto_responde_422_com_o_motivo(montar):
    cliente, _, repositorio = montar(detector=DetectorFalso(None))

    corpo = conferir_erro(cliente.post(f"/rostos/{ALUNO}/cadastro", headers=CABECALHO), 422, "QUALIDADE_INSUFICIENTE")

    assert "nenhum rosto" in corpo["message"]
    assert not repositorio.tem(ALUNO)


def test_substituir_invalido_responde_400_sem_ecoar_o_valor(montar):
    cliente, _, _ = montar()

    corpo = conferir_erro(cliente.post(f"/rostos/{ALUNO}/cadastro?substituir=talvez", headers=CABECALHO),
                          400, "ENTRADA_INVALIDA")

    assert "talvez" not in str(corpo)
    assert corpo["fieldErrors"][0]["field"] == "substituir"


def cadastro_em_segundo_plano(cliente: TestClient, aluno_id: str) -> tuple[threading.Thread, dict]:
    resultado: dict = {}

    def chamar():
        resultado["resposta"] = cliente.post(f"/rostos/{aluno_id}/cadastro", headers=CABECALHO)

    thread = threading.Thread(target=chamar)
    thread.start()
    return thread, resultado


def test_exclusao_durante_o_cadastro_cancela_e_nada_e_gravado(montar):
    liberar = threading.Event()
    camera = CameraDeTeste(liberar=liberar)
    cliente, _, repositorio = montar(camera=camera)
    thread, resultado = cadastro_em_segundo_plano(cliente, ALUNO)
    assert camera.comecou.wait(5)

    excluir = cliente.delete(f"/rostos/{ALUNO}", headers=CABECALHO)
    liberar.set()
    thread.join(10)

    assert excluir.status_code == 204
    conferir_erro(resultado["resposta"], 409, "CADASTRO_CANCELADO")
    assert not repositorio.tem(ALUNO)


def test_outro_cadastro_em_andamento_responde_409_na_hora_e_o_primeiro_continua(montar):
    liberar = threading.Event()
    camera = CameraDeTeste(liberar=liberar)
    cliente, _, repositorio = montar(camera=camera)
    thread, resultado = cadastro_em_segundo_plano(cliente, ALUNO)
    assert camera.comecou.wait(5)

    inicio = time.perf_counter()
    segundo = cliente.post(f"/rostos/{OUTRO}/cadastro", headers=CABECALHO)
    decorrido = time.perf_counter() - inicio
    liberar.set()
    thread.join(10)

    conferir_erro(segundo, 409, "CADASTRO_EM_ANDAMENTO")
    assert decorrido < 0.1
    assert not repositorio.tem(OUTRO)
    assert resultado["resposta"].status_code == 201
    assert repositorio.tem(ALUNO)


# ---- exclusão -----------------------------------------------------------------------------------------

def test_exclusao_apaga_os_vetores_e_a_identificacao_deixa_de_achar(montar):
    cliente, _, repositorio = montar()
    cliente.post(f"/rostos/{ALUNO}/cadastro", headers=CABECALHO)
    assert identificar(cliente).json()["alunoId"] == ALUNO

    resposta = cliente.delete(f"/rostos/{ALUNO}", headers=CABECALHO)

    assert resposta.status_code == 204
    assert not repositorio.tem(ALUNO)
    assert identificar(cliente).json() == {
        "alunoId": None, "semelhanca": 0.0, "vivacidade": pytest.approx(0.95), "motivo": "DESCONHECIDO"
    }


def test_exclusao_sem_vetores_tambem_responde_204(montar):
    cliente, _, _ = montar()

    assert cliente.delete(f"/rostos/{ALUNO}", headers=CABECALHO).status_code == 204


# ---- identificação ------------------------------------------------------------------------------------

def test_imagem_sem_rosto_responde_sem_rosto(montar):
    cliente, _, _ = montar(detector=DetectorFalso(None))

    resposta = identificar(cliente)

    assert resposta.status_code == 200
    assert resposta.json() == {"alunoId": None, "semelhanca": None, "vivacidade": None, "motivo": "SEM_ROSTO"}


def test_foto_ou_tela_responde_fraude_sem_ir_ao_1_n(montar):
    cliente, _, _ = montar(vivacidade=0.42)
    cliente.post(f"/rostos/{ALUNO}/cadastro", headers=CABECALHO)  # a qualidade do cadastro é falsa aqui

    resposta = identificar(cliente)

    assert resposta.json() == {"alunoId": None, "semelhanca": None, "vivacidade": pytest.approx(0.42),
                               "motivo": "FRAUDE"}


def test_imagem_acima_de_2_mb_responde_400(montar):
    cliente, _, _ = montar()

    corpo = conferir_erro(identificar(cliente, b"\0" * int(2.1 * 1024 * 1024)), 400, "IMAGEM_INVALIDA")

    assert corpo["message"] == "imagem acima de 2 MB"


def test_tipo_que_nao_e_jpeg_nem_png_responde_400(montar):
    cliente, _, _ = montar()

    conferir_erro(identificar(cliente, b"GIF89a", tipo="image/gif"), 400, "IMAGEM_INVALIDA")


def test_bytes_que_nao_sao_imagem_respondem_400(montar):
    cliente, _, _ = montar()

    conferir_erro(identificar(cliente, b"nao sou uma imagem"), 400, "IMAGEM_INVALIDA")


def test_imagem_de_1_9_mb_nao_grava_nada_no_temporario(montar, tmp_path, monkeypatch):
    temporaria = tmp_path / "temporaria"
    temporaria.mkdir()
    monkeypatch.setattr(tempfile, "tempdir", str(temporaria))
    monkeypatch.setenv("TMP", str(temporaria))
    monkeypatch.setenv("TEMP", str(temporaria))
    ruido = np.random.default_rng(7).integers(0, 256, (790, 800, 3), dtype=np.uint8)
    corpo = png(ruido)
    assert 1.8 * 1024 * 1024 < len(corpo) < 2 * 1024 * 1024
    cliente, _, _ = montar(detector=DetectorFalso(None))

    resposta = identificar(cliente, corpo)

    assert resposta.status_code == 200
    assert list(temporaria.iterdir()) == []


def test_ao_subir_carrega_os_vetores_ja_gravados(tmp_path):
    cifrador = CifradorDeVetor(os.urandom(32))
    repositorio = RepositorioDeVetores(tmp_path / "biometria.db", cifrador)
    repositorio.gravar(ALUNO, [vetor_do_rosto(1)] * 3)
    reconhecedor = Reconhecedor(limiar=0.363)

    ServicoDeRostos(CameraDeTeste(), DetectorFalso(ROSTO), lambda _q, _r: Qualidade(True, ()), VetorizadorFixo(),
                    lambda _q, _r: 0.9, repositorio, reconhecedor, 0.80)

    assert reconhecedor.quantidade == 3
    repositorio.fechar()


def test_nao_cria_app_sem_token():
    with pytest.raises(ValueError):
        criar_app(object(), "")


def test_identificar_com_os_modelos_reais_barra_a_foto(tmp_path):
    """YuNet, MiniFASNet e SFace de verdade com a foto de domínio público (D-2): foto impressa = FRAUDE."""
    from pathlib import Path

    from face_service.detector import DetectorDeRosto
    from face_service.reconhecedor import Vetorizador
    from face_service.vivacidade import AvaliadorDeVivacidade

    repositorio = RepositorioDeVetores(tmp_path / "biometria.db", CifradorDeVetor(os.urandom(32)))
    servico = ServicoDeRostos(CameraDeTeste(), DetectorDeRosto(), lambda _q, _r: Qualidade(True, ()), Vetorizador(),
                              AvaliadorDeVivacidade(), repositorio, Reconhecedor(limiar=0.363), 0.80)
    cliente = TestClient(criar_app(servico, TOKEN))
    foto = (Path(__file__).parent / "imagens" / "armstrong.jpg").read_bytes()

    resposta = identificar(cliente, foto, tipo="image/jpeg").json()

    assert resposta["motivo"] == "FRAUDE"
    assert 0.0 <= resposta["vivacidade"] < 0.80
    assert resposta["alunoId"] is None
    repositorio.fechar()


# ---- revisão da F6 ------------------------------------------------------------------------------------

def test_janela_sabe_do_cadastro_em_andamento_e_do_progresso(montar):
    liberar = threading.Event()
    camera = CameraDeTeste(liberar=liberar)
    cliente, servico, _ = montar(camera=camera)
    assert not servico.painel.situacao()[0]
    thread, resultado = cadastro_em_segundo_plano(cliente, ALUNO)
    assert camera.comecou.wait(5)

    assert servico.painel.situacao()[0] is True
    liberar.set()
    thread.join(10)

    assert resultado["resposta"].status_code == 201
    assert servico.painel.situacao() == (False, None)


def test_painel_desliga_mesmo_com_cadastro_recusado(montar):
    cliente, servico, _ = montar(detector=DetectorFalso(None))

    cliente.post(f"/rostos/{ALUNO}/cadastro", headers=CABECALHO)

    assert servico.painel.situacao() == (False, None)


def test_banco_ocupado_responde_503_no_formato_de_erro(montar, monkeypatch):
    import sqlite3

    cliente, _, repositorio = montar()

    def ocupado(*_args, **_kwargs):
        raise sqlite3.OperationalError("database is locked")

    monkeypatch.setattr(repositorio, "gravar", ocupado)

    corpo = conferir_erro(cliente.post(f"/rostos/{ALUNO}/cadastro", headers=CABECALHO), 503, "BANCO_OCUPADO")
    assert "locked" not in corpo["message"]


def test_erro_inesperado_responde_500_no_formato_de_erro(montar):
    class DetectorQueQuebra:
        def detectar_maior(self, _quadro):
            raise RuntimeError("segredo interno")

    cliente, _, _ = montar(detector=DetectorQueQuebra())
    cliente = TestClient(cliente.app, raise_server_exceptions=False)

    corpo = conferir_erro(identificar(cliente), 500, "ERRO_INTERNO")
    assert "segredo" not in str(corpo)


def test_imagem_com_dimensoes_enormes_e_recusada_antes_de_decodificar(montar):
    cliente, _, _ = montar()
    enorme = cv2.imencode(".png", np.zeros((4200, 300, 3), dtype=np.uint8))[1].tobytes()

    corpo = conferir_erro(identificar(cliente, enorme), 400, "IMAGEM_INVALIDA")

    assert "4096" in corpo["message"]


def test_saude_nao_conta_as_pessoas_de_teste(montar):
    cliente, _, repositorio = montar()
    repositorio.gravar_pessoa_de_teste("diego", [vetor_do_rosto(1)] * 5)
    repositorio.gravar(ALUNO, [vetor_do_rosto(2)] * 3)

    assert cliente.get("/saude").json() == {"camera": "ok", "alunos": 1, "vetores": 3}


def test_cancelar_todos_interrompe_o_cadastro_em_andamento(montar):
    liberar = threading.Event()
    camera = CameraDeTeste(liberar=liberar)
    cliente, servico, repositorio = montar(camera=camera)
    thread, resultado = cadastro_em_segundo_plano(cliente, ALUNO)
    assert camera.comecou.wait(5)

    servico.cancelar_todos()
    liberar.set()
    thread.join(10)

    conferir_erro(resultado["resposta"], 409, "CADASTRO_CANCELADO")
    assert not repositorio.tem(ALUNO)
