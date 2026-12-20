import base64
import os

import pytest

from face_service.__main__ import main


def test_cadastrar_com_chave_de_16_bytes_termina_antes_de_abrir_a_camera(monkeypatch, capsys):
    monkeypatch.setenv("BIOMETRIA_CHAVE", base64.b64encode(os.urandom(16)).decode())
    monkeypatch.setattr("face_service.__main__.Camera", lambda **_: pytest.fail("abriu a câmera"))

    assert main(["cadastrar", "diego"]) == 1
    assert "BIOMETRIA_CHAVE precisa ter 32 bytes" in capsys.readouterr().err


def test_apelido_em_branco_e_recusado(monkeypatch, capsys):
    monkeypatch.setenv("BIOMETRIA_CHAVE", base64.b64encode(os.urandom(32)).decode())
    monkeypatch.setattr("face_service.__main__.Camera", lambda **_: pytest.fail("abriu a câmera"))

    assert main(["cadastrar", "  "]) == 1
    assert "apelido" in capsys.readouterr().err


def test_limpar_medicao_apaga_e_lista(monkeypatch, tmp_path, capsys):
    (tmp_path / "biometria.db").write_bytes(b"x")
    monkeypatch.setattr("face_service.__main__.PASTA_DADOS", tmp_path)

    assert main(["limpar-medicao"]) == 0
    assert not (tmp_path / "biometria.db").exists()
    assert "biometria.db" in capsys.readouterr().out


def test_catraca_com_chave_invalida_termina_antes_de_abrir_a_camera(monkeypatch, capsys):
    monkeypatch.setenv("BIOMETRIA_CHAVE", "curta")
    monkeypatch.setattr("face_service.__main__.Camera", lambda **_: pytest.fail("abriu a câmera"))

    assert main(["catraca"]) == 1
    assert "BIOMETRIA_CHAVE precisa ter 32 bytes" in capsys.readouterr().err


def test_limiar_com_virgula_no_env_explica_sem_traceback(monkeypatch, capsys):
    monkeypatch.setenv("LIMIAR_SEMELHANCA", "0,41")

    assert main(["limpar-medicao"]) == 1
    assert "LIMIAR_SEMELHANCA precisa ser um número de 0 a 1" in capsys.readouterr().err


def test_limpar_medicao_com_banco_aberto_explica(monkeypatch, tmp_path, capsys):
    monkeypatch.setattr("face_service.__main__.PASTA_DADOS", tmp_path)

    def travado(_pasta):
        raise PermissionError("em uso")

    monkeypatch.setattr("face_service.__main__.limpar_medicao", travado)

    assert main(["limpar-medicao"]) == 1
    assert "feche a catraca" in capsys.readouterr().err
