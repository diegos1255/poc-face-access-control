from pathlib import Path

import cv2
import numpy as np
import pytest

from face_service.detector import DetectorDeRosto, Rosto
from face_service.modelos import ModeloCorrompido
from face_service.vivacidade import (
    AGUARDANDO,
    FRAUDE,
    REAL,
    AvaliadorDeVivacidade,
    SequenciaDeVivacidade,
    caixa_ampliada,
)

IMAGENS = Path(__file__).parent / "imagens"


def registrar_todos(sequencia: SequenciaDeVivacidade, valores: list[float]) -> list[str]:
    return [sequencia.registrar(valor) for valor in valores]


def test_3_quadros_reais_seguidos_seguem_para_o_1_n():
    assert registrar_todos(SequenciaDeVivacidade(0.80, 3), [0.95, 0.91, 0.88]) == [AGUARDANDO, AGUARDANDO, REAL]


def test_quadro_falso_no_meio_recomeca_a_sequencia():
    sequencia = SequenciaDeVivacidade(0.80, 3)

    assert registrar_todos(sequencia, [0.95, 0.42, 0.93]) == [AGUARDANDO] * 3
    assert registrar_todos(sequencia, [0.90, 0.85]) == [AGUARDANDO, REAL]


def test_3_quadros_falsos_seguidos_viram_fraude():
    assert registrar_todos(SequenciaDeVivacidade(0.80, 3), [0.42, 0.35, 0.51]) == [AGUARDANDO, AGUARDANDO, FRAUDE]


def test_exatamente_no_limiar_conta_como_real():
    assert SequenciaDeVivacidade(0.80, 1).registrar(0.80) == REAL


def test_depois_da_decisao_a_sequencia_recomeca():
    sequencia = SequenciaDeVivacidade(0.80, 2)
    registrar_todos(sequencia, [0.9, 0.9])

    assert sequencia.registrar(0.9) == AGUARDANDO


def test_reiniciar_zera_a_sequencia():
    sequencia = SequenciaDeVivacidade(0.80, 3)
    registrar_todos(sequencia, [0.9, 0.9])
    sequencia.reiniciar()

    assert sequencia.registrar(0.9) == AGUARDANDO


def test_quantidade_de_quadros_reais_vem_da_configuracao():
    assert registrar_todos(SequenciaDeVivacidade(0.80, 5), [0.9] * 5)[-1] == REAL
    assert registrar_todos(SequenciaDeVivacidade(0.80, 5), [0.9] * 4)[-1] == AGUARDANDO


def test_caixa_ampliada_2_7_vezes_em_volta_do_centro():
    # rosto 100x100 com centro em (640, 360) num quadro 1280x720
    assert caixa_ampliada(1280, 720, (590.0, 310.0, 100.0, 100.0)) == (505, 225, 775, 495)


def test_caixa_ampliada_encostada_na_borda_e_empurrada_para_dentro():
    assert caixa_ampliada(1280, 720, (0.0, 0.0, 100.0, 100.0)) == (0, 0, 270, 270)


def test_caixa_maior_que_o_quadro_reduz_a_escala():
    x0, y0, x1, y1 = caixa_ampliada(640, 480, (200.0, 100.0, 300.0, 300.0))

    assert (y0, y1) == (0, 479)
    assert x1 - x0 == 479


def test_modelo_real_devolve_valor_entre_0_e_1():
    imagem = cv2.imread(str(IMAGENS / "armstrong.jpg"))
    rosto = DetectorDeRosto().detectar_maior(imagem)

    valor = AvaliadorDeVivacidade()(imagem, rosto)

    assert 0.0 <= valor <= 1.0


def test_rosto_fora_do_quadro_nao_quebra():
    quadro = np.zeros((720, 1280, 3), dtype=np.uint8)
    rosto = Rosto(caixa=(1270.0, 710.0, 50.0, 50.0), pontos=((0.0, 0.0),) * 5, confianca=0.9)

    assert 0.0 <= AvaliadorDeVivacidade()(quadro, rosto) <= 1.0


def test_modelo_ausente_explica_o_que_fazer(tmp_path):
    with pytest.raises(FileNotFoundError, match="converter_minifasnet.py"):
        AvaliadorDeVivacidade(caminho_modelo=tmp_path / "nao-existe.onnx")


def test_modelo_com_sha_diferente_e_recusado(tmp_path):
    falso = tmp_path / "minifasnet.onnx"
    falso.write_bytes(b"truncado")

    with pytest.raises(ModeloCorrompido, match="converter_minifasnet.py"):
        AvaliadorDeVivacidade(caminho_modelo=falso)
