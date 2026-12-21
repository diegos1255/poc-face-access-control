import numpy as np
import pytest

from face_service.detector import Rosto
from face_service.qualidade import AvaliadorDeQualidade, Medidas, avaliar_medidas, medir

BOAS = Medidas(altura=200, nitidez=150.0, brilho=120.0, desvio_nariz=0.05)


def com(**mudancas) -> Medidas:
    return Medidas(**{**BOAS.__dict__, **mudancas})


def rosto(caixa=(100.0, 100.0, 160.0, 200.0), nariz_x=180.0) -> Rosto:
    # olhos em x=130 e x=230 (distância 100, meio em 180)
    pontos = ((130.0, 160.0), (230.0, 160.0), (nariz_x, 200.0), (150.0, 250.0), (210.0, 250.0))
    return Rosto(caixa=caixa, pontos=pontos, confianca=0.95)


def test_medidas_boas_passam():
    assert avaliar_medidas(BOAS).ok
    assert avaliar_medidas(BOAS).motivos == ()


@pytest.mark.parametrize(("altura", "ok"), [(119, False), (120, True)])
def test_altura_minima_de_120_px(altura, ok):
    qualidade = avaliar_medidas(com(altura=altura))

    assert qualidade.ok is ok
    assert ("rosto pequeno" in qualidade.motivos) is not ok


@pytest.mark.parametrize(("nitidez", "ok"), [(79.0, False), (80.0, True)])
def test_nitidez_minima_de_80(nitidez, ok):
    qualidade = avaliar_medidas(com(nitidez=nitidez))

    assert qualidade.ok is ok
    assert ("imagem tremida" in qualidade.motivos) is not ok


@pytest.mark.parametrize(
    ("brilho", "motivo"), [(59.0, "pouca luz"), (60.0, None), (200.0, None), (201.0, "luz demais")]
)
def test_brilho_de_60_a_200(brilho, motivo):
    qualidade = avaliar_medidas(com(brilho=brilho))

    assert qualidade.ok is (motivo is None)
    assert qualidade.motivos == ((motivo,) if motivo else ())


@pytest.mark.parametrize(("nariz_x", "ok"), [(200.0, True), (201.0, False), (159.0, False), (160.0, True)])
def test_desvio_do_nariz_ate_20_por_cento_da_distancia_entre_os_olhos(nariz_x, ok):
    imagem = np.full((720, 1280, 3), 120, dtype=np.uint8)

    medidas = medir(imagem, rosto(nariz_x=nariz_x))
    qualidade = avaliar_medidas(com(desvio_nariz=medidas.desvio_nariz))

    assert qualidade.ok is ok
    assert ("olhe para a câmera" in qualidade.motivos) is not ok


def test_varios_motivos_juntos():
    qualidade = avaliar_medidas(Medidas(altura=80, nitidez=10.0, brilho=30.0, desvio_nariz=0.5))

    assert qualidade.motivos == ("rosto pequeno", "imagem tremida", "pouca luz", "olhe para a câmera")


def test_mede_brilho_e_nitidez_so_no_recorte_do_rosto():
    imagem = np.full((720, 1280, 3), 250, dtype=np.uint8)  # fundo estourado
    imagem[100:300, 100:260] = 59  # rosto escuro e liso

    medidas = medir(imagem, rosto())

    assert medidas.altura == 200
    assert medidas.brilho == pytest.approx(59.0)
    assert medidas.nitidez == pytest.approx(0.0)


def test_recorte_com_detalhe_tem_nitidez_alta():
    imagem = np.zeros((720, 1280, 3), dtype=np.uint8)
    imagem[100:300:2, 100:260] = 255  # listras finas

    assert medir(imagem, rosto()).nitidez > 1000


def test_caixa_toda_fora_do_quadro_e_recusada_sem_erro():
    imagem = np.full((720, 1280, 3), 120, dtype=np.uint8)

    medidas = medir(imagem, rosto(caixa=(-300.0, 800.0, 160.0, 200.0)))

    assert not avaliar_medidas(medidas).ok
    assert medidas.brilho == 0.0


def test_caixa_que_passa_da_borda_e_recortada_sem_erro():
    imagem = np.full((720, 1280, 3), 120, dtype=np.uint8)

    medidas = medir(imagem, rosto(caixa=(-30.0, 600.0, 160.0, 200.0)))

    assert medidas.brilho == pytest.approx(120.0)


def test_amostra_com_vivacidade_baixa_e_recusada():
    qualidade = avaliar_medidas(com(vivacidade=0.50))

    assert not qualidade.ok
    assert qualidade.motivos == ("não parece uma pessoa real",)


def test_vivacidade_no_limiar_passa():
    assert avaliar_medidas(com(vivacidade=0.80)).ok


def test_avaliador_com_vivacidade_mede_e_recusa():
    imagem = np.full((720, 1280, 3), 120, dtype=np.uint8)
    imagem[100:300:2, 100:260] = 200  # nítido e com brilho bom
    avaliador = AvaliadorDeQualidade(vivacidade=lambda _q, _r: 0.3, limiar_vivacidade=0.80)

    qualidade = avaliador(imagem, rosto())

    assert qualidade.motivos == ("não parece uma pessoa real",)


def test_avaliador_sem_vivacidade_nao_cobra_vivacidade():
    imagem = np.full((720, 1280, 3), 120, dtype=np.uint8)
    imagem[100:300:2, 100:260] = 200

    assert AvaliadorDeQualidade()(imagem, rosto()).ok
