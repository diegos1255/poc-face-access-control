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


def test_limiar_de_semelhanca_padrao_e_do_ambiente():
    assert Config.de_ambiente({}).limiar_semelhanca == 0.363
    assert Config.de_ambiente({"LIMIAR_SEMELHANCA": "0.41"}).limiar_semelhanca == 0.41


def test_limiar_fora_de_0_a_1_e_recusado():
    with pytest.raises(ValueError, match="LIMIAR_SEMELHANCA"):
        Config.de_ambiente({"LIMIAR_SEMELHANCA": "1.5"})


def test_vivacidade_padrao_e_do_ambiente():
    padrao = Config.de_ambiente({})
    assert (padrao.limiar_vivacidade, padrao.quadros_reais) == (0.80, 3)

    lida = Config.de_ambiente({"LIMIAR_VIVACIDADE": "0.9", "QUADROS_REAIS": "5"})
    assert (lida.limiar_vivacidade, lida.quadros_reais) == (0.9, 5)


def test_quadros_reais_precisa_ser_pelo_menos_1():
    with pytest.raises(ValueError, match="QUADROS_REAIS"):
        Config.de_ambiente({"QUADROS_REAIS": "0"})


def test_le_o_token_de_servico_do_ambiente():
    assert Config.de_ambiente({"SERVICE_TOKEN": "abc"}).service_token == "abc"
    assert Config.de_ambiente({}).service_token is None


def test_banco_dos_vetores_padrao_e_o_postgres_da_f9():
    config = Config.de_ambiente({})
    assert config.biometria_banco == "postgres"
    assert config.biometria_db_url == "postgresql://biometria_app@127.0.0.1:5450/academia"
    assert config.access_api_url == "http://127.0.0.1:8180"


def test_le_banco_url_senha_e_access_api_do_ambiente():
    config = Config.de_ambiente({"BIOMETRIA_BANCO": "SQLite", "BIOMETRIA_DB_URL": "postgresql://x@h:1/db",
                                 "BIOMETRIA_DB_PASSWORD": "s", "ACCESS_API_URL": "http://h:9"})
    assert config.biometria_banco == "sqlite"
    assert config.biometria_db_url == "postgresql://x@h:1/db"
    assert config.biometria_db_password == "s"
    assert config.access_api_url == "http://h:9"


def test_banco_desconhecido_e_recusado():
    with pytest.raises(ValueError, match="BIOMETRIA_BANCO precisa ser sqlite ou postgres"):
        Config.de_ambiente({"BIOMETRIA_BANCO": "mysql"})
