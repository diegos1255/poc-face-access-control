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
