import time
from pathlib import Path

import cv2
import numpy as np
import pytest

from face_service.detector import DetectorDeRosto
from face_service.reconhecedor import Reconhecedor, Vetorizador

IMAGENS = Path(__file__).parent / "imagens"


@pytest.fixture(scope="module")
def vetorizador() -> Vetorizador:
    return Vetorizador()


def test_gera_vetor_de_128_float32_normalizado(vetorizador):
    imagem = cv2.imread(str(IMAGENS / "armstrong.jpg"))
    rosto = DetectorDeRosto().detectar_maior(imagem)

    vetor = vetorizador(imagem, rosto)

    assert vetor.dtype == np.float32
    assert vetor.shape == (128,)
    assert len(vetor.tobytes()) == 512
    assert np.linalg.norm(vetor) == pytest.approx(1.0, abs=1e-5)


def test_mesma_foto_da_o_mesmo_vetor_e_pessoas_diferentes_nao(vetorizador):
    detector = DetectorDeRosto()
    armstrong = cv2.imread(str(IMAGENS / "armstrong.jpg"))
    jemison = cv2.imread(str(IMAGENS / "jemison.jpg"))

    a1 = vetorizador(armstrong, detector.detectar_maior(armstrong))
    a2 = vetorizador(armstrong, detector.detectar_maior(armstrong))
    j = vetorizador(jemison, detector.detectar_maior(jemison))

    assert float(a1 @ a2) == pytest.approx(1.0, abs=1e-5)
    assert float(a1 @ j) < 0.363


def test_modelo_ausente_explica_o_que_fazer(tmp_path):
    with pytest.raises(FileNotFoundError, match="Rode scripts/baixar_modelos.py"):
        Vetorizador(caminho_modelo=tmp_path / "nao-existe.onnx")


# ---- 1:N (REQ-04) ---------------------------------------------------------------------------------------

def unitario(*componentes: tuple[int, float]) -> np.ndarray:
    vetor = np.zeros(128, dtype=np.float32)
    for indice, valor in componentes:
        vetor[indice] = valor
    return vetor


def com_semelhanca(valor: float, eixo_livre: int) -> np.ndarray:
    """Vetor de norma 1 cujo cosseno com o eixo 0 é `valor`."""
    return unitario((0, valor), (eixo_livre, float(np.sqrt(1 - valor**2))))


ENTRADA = unitario((0, 1.0))


def test_identifica_o_mais_parecido_acima_do_limiar():
    reconhecedor = Reconhecedor(limiar=0.363)
    reconhecedor.carregar([("a", com_semelhanca(0.72, 1)), ("b", com_semelhanca(0.21, 2))])

    resultado = reconhecedor.identificar(ENTRADA)

    assert resultado.aluno_id == "a"
    assert resultado.semelhanca == pytest.approx(0.72, abs=1e-6)


def test_abaixo_do_limiar_e_desconhecido():
    reconhecedor = Reconhecedor(limiar=0.363)
    reconhecedor.carregar([("a", com_semelhanca(0.30, 1))])

    resultado = reconhecedor.identificar(ENTRADA)

    assert resultado.aluno_id is None
    assert resultado.semelhanca == pytest.approx(0.30, abs=1e-6)


def test_limiar_e_inclusivo():
    reconhecedor = Reconhecedor(limiar=0.363)
    reconhecedor.carregar([("a", com_semelhanca(0.363, 1))])

    assert reconhecedor.identificar(ENTRADA).aluno_id == "a"


def test_sem_vetores_e_desconhecido_sem_erro():
    resultado = Reconhecedor(limiar=0.363).identificar(ENTRADA)

    assert resultado.aluno_id is None
    assert resultado.semelhanca == 0.0


def test_vence_o_melhor_vetor_mesmo_com_varios_do_mesmo_aluno():
    reconhecedor = Reconhecedor(limiar=0.363)
    reconhecedor.carregar([("a", com_semelhanca(0.40, 1)), ("b", com_semelhanca(0.55, 2)), ("a", com_semelhanca(0.50, 3))])

    assert reconhecedor.identificar(ENTRADA).aluno_id == "b"


def test_vetor_sem_norma_1_e_normalizado_na_carga():
    reconhecedor = Reconhecedor(limiar=0.363)
    reconhecedor.carregar([("a", com_semelhanca(0.72, 1) * 5)])

    assert reconhecedor.identificar(ENTRADA).semelhanca == pytest.approx(0.72, abs=1e-6)


def test_2500_vetores_comparacao_media_abaixo_de_5_ms():
    gerador = np.random.default_rng(7)
    reconhecedor = Reconhecedor(limiar=0.363)
    reconhecedor.carregar([(f"id{i}", gerador.standard_normal(128).astype(np.float32)) for i in range(2500)])
    entrada = gerador.standard_normal(128).astype(np.float32)
    entrada /= np.linalg.norm(entrada)

    inicio = time.perf_counter()
    for _ in range(100):
        reconhecedor.identificar(entrada)
    media_ms = (time.perf_counter() - inicio) / 100 * 1000

    assert media_ms < 5


def test_mesma_pessoa_e_mais_parecida_que_pessoas_diferentes_com_o_sface_real(vetorizador):
    detector = DetectorDeRosto()

    def vetor(nome: str) -> np.ndarray:
        imagem = cv2.imread(str(IMAGENS / nome))
        return vetorizador(imagem, detector.detectar_maior(imagem))

    armstrong, armstrong_2, jemison = vetor("armstrong.jpg"), vetor("armstrong-2.jpg"), vetor("jemison.jpg")

    assert float(armstrong @ armstrong_2) > float(armstrong @ jemison)
    assert float(armstrong @ armstrong_2) > float(armstrong_2 @ jemison)


def test_decisao_local_com_os_modelos_reais_libera_a_mesma_pessoa_e_nega_outra(vetorizador):
    from face_service.catraca import DecisorLocal

    detector = DetectorDeRosto()
    armstrong = cv2.imread(str(IMAGENS / "armstrong.jpg"))
    reconhecedor = Reconhecedor(limiar=0.363)
    reconhecedor.carregar([("id-a", vetorizador(armstrong, detector.detectar_maior(armstrong)))])
    decisor = DecisorLocal(vetorizador, reconhecedor, {"id-a": "armstrong"})

    outra_foto = cv2.imread(str(IMAGENS / "armstrong-2.jpg"))
    jemison = cv2.imread(str(IMAGENS / "jemison.jpg"))

    assert decisor.decidir(outra_foto, detector.detectar_maior(outra_foto)).texto == "LIBERADO — armstrong"
    assert decisor.decidir(jemison, detector.detectar_maior(jemison)).texto == "NEGADO — desconhecido"


def test_vetor_zerado_ou_invalido_e_descartado_na_carga():
    reconhecedor = Reconhecedor(limiar=0.363)
    nan = np.full(128, np.nan, dtype=np.float32)
    reconhecedor.carregar([("zero", np.zeros(128, dtype=np.float32)), ("nan", nan), ("a", com_semelhanca(0.72, 1))])

    resultado = reconhecedor.identificar(ENTRADA)

    assert reconhecedor.quantidade == 1
    assert resultado.aluno_id == "a"
    assert resultado.semelhanca == pytest.approx(0.72, abs=1e-6)


# ---- REQ-16: um rosto em um cadastro só ---------------------------------------------------------------

A = "aaaaaaaa-0000-4000-8000-00000000000a"
B = "bbbbbbbb-0000-4000-8000-00000000000b"


def cosseno_com_e1(cosseno: float) -> np.ndarray:
    """Vetor cujo cosseno com e1 é exatamente `cosseno`."""
    vetor = np.zeros(128, dtype=np.float32)
    vetor[0], vetor[1] = cosseno, np.sqrt(1 - cosseno**2)
    return vetor


E1 = cosseno_com_e1(1.0)
LONGE = cosseno_com_e1(0.0)


def test_amostra_no_limiar_com_outro_aluno_e_recusada():
    reconhecedor = Reconhecedor(limiar=0.363)
    reconhecedor.carregar([(A, E1)])

    outro = reconhecedor.rosto_de_outro([LONGE, LONGE, cosseno_com_e1(0.363), LONGE, LONGE], B)

    assert outro.aluno_id == A
    assert outro.semelhanca == pytest.approx(0.363, abs=1e-6)


def test_maior_semelhanca_logo_abaixo_do_limiar_grava():
    reconhecedor = Reconhecedor(limiar=0.363)
    reconhecedor.carregar([(A, E1)])

    assert reconhecedor.rosto_de_outro([cosseno_com_e1(0.362)] * 5, B) is None


def test_o_limiar_e_o_configurado_e_nao_um_numero_fixo():
    reconhecedor = Reconhecedor(limiar=0.41)
    reconhecedor.carregar([(A, E1)])

    assert reconhecedor.rosto_de_outro([cosseno_com_e1(0.38)] * 5, B) is None


def test_com_3_amostras_basta_uma_parecida_com_outro_aluno():
    reconhecedor = Reconhecedor(limiar=0.363)
    reconhecedor.carregar([(A, E1), (A, LONGE)])

    outro = reconhecedor.rosto_de_outro([LONGE * -1, cosseno_com_e1(0.50), cosseno_com_e1(-0.2)], B)

    assert outro.aluno_id == A


def test_os_vetores_do_proprio_aluno_nao_contam():
    reconhecedor = Reconhecedor(limiar=0.363)
    reconhecedor.carregar([(B, E1)])

    assert reconhecedor.rosto_de_outro([E1] * 5, B) is None


def test_sem_vetores_no_banco_grava():
    assert Reconhecedor(limiar=0.363).rosto_de_outro([E1] * 5, B) is None
