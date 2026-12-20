import base64
import os

import pytest
from cryptography.exceptions import InvalidTag

from face_service.cripto import ChaveInvalida, CifradorDeVetor, chave_de_base64, id_canonico

CHAVE = os.urandom(32)
DADO = os.urandom(512)


def test_cifra_e_decifra_com_o_mesmo_dado_associado():
    cifrador = CifradorDeVetor(CHAVE)

    nonce, cifrado = cifrador.cifrar(DADO, "a")

    assert len(nonce) == 12
    assert len(cifrado) == 528
    assert cifrado[:512] != DADO
    assert cifrador.decifrar(nonce, cifrado, "a") == DADO


def test_dado_associado_diferente_falha():
    cifrador = CifradorDeVetor(CHAVE)
    nonce, cifrado = cifrador.cifrar(DADO, "a")

    with pytest.raises(InvalidTag):
        cifrador.decifrar(nonce, cifrado, "b")


def test_chave_errada_falha():
    nonce, cifrado = CifradorDeVetor(CHAVE).cifrar(DADO, "a")

    with pytest.raises(InvalidTag):
        CifradorDeVetor(os.urandom(32)).decifrar(nonce, cifrado, "a")


def test_nonce_novo_a_cada_cifra():
    cifrador = CifradorDeVetor(CHAVE)

    assert cifrador.cifrar(DADO, "a")[0] != cifrador.cifrar(DADO, "a")[0]


def test_chave_de_32_bytes_em_base64():
    assert chave_de_base64(base64.b64encode(CHAVE).decode()) == CHAVE


@pytest.mark.parametrize("valor", [base64.b64encode(os.urandom(16)).decode(), "", None, "não é base64!"])
def test_chave_com_outro_tamanho_ou_ausente_e_recusada(valor):
    with pytest.raises(ChaveInvalida, match="BIOMETRIA_CHAVE precisa ter 32 bytes"):
        chave_de_base64(valor)


def test_id_canonico_em_minusculas_com_hifen():
    assert id_canonico("A0EEBC999C0B4EF8BB6D6BB9BD380A11") == "a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11"


def test_id_que_nao_e_uuid_e_recusado():
    with pytest.raises(ValueError):
        id_canonico("diego")
