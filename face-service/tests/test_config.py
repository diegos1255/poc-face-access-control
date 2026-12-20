import pytest

from face_service.config import Config


def test_indice_da_camera_padrao_e_zero():
    assert Config.de_ambiente({}).camera_indice == 0


def test_le_o_indice_da_camera_do_ambiente():
    assert Config.de_ambiente({"CAMERA_INDICE": "2"}).camera_indice == 2


def test_indice_invalido_explica_o_erro():
    with pytest.raises(ValueError, match="CAMERA_INDICE precisa ser um número inteiro"):
        Config.de_ambiente({"CAMERA_INDICE": "webcam"})


def test_le_a_chave_da_biometria_sem_validar_na_leitura():
    assert Config.de_ambiente({"BIOMETRIA_CHAVE": "abc"}).biometria_chave == "abc"
    assert Config.de_ambiente({}).biometria_chave is None
