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


def test_limpar_medicao_registra_no_relatorio_de_fraude(monkeypatch, tmp_path):
    (tmp_path / "biometria.db").write_bytes(b"x")
    relatorio = tmp_path / "fraude.md"
    relatorio.write_text("# Fraude\n", encoding="utf-8")
    monkeypatch.setattr("face_service.__main__.PASTA_DADOS", tmp_path)
    monkeypatch.setattr("face_service.__main__.RELATORIO_FRAUDE", relatorio)

    assert main(["limpar-medicao"]) == 0
    assert "1 arquivo(s) apagado(s)" in relatorio.read_text(encoding="utf-8")


def test_limpar_medicao_sem_relatorio_de_fraude_com_csv_pendente_recusa(monkeypatch, tmp_path, capsys):
    (tmp_path / "medicao-fraude.csv").write_text("x", encoding="utf-8")
    monkeypatch.setattr("face_service.__main__.PASTA_DADOS", tmp_path)
    monkeypatch.setattr("face_service.__main__.RELATORIO_FRAUDE", tmp_path / "fraude.md")

    assert main(["limpar-medicao"]) == 1
    assert (tmp_path / "medicao-fraude.csv").exists()
    assert "relatorio" in capsys.readouterr().err


def test_limpar_medicao_com_forcar_apaga_mesmo_sem_relatorio(monkeypatch, tmp_path, capsys):
    (tmp_path / "medicao-fraude.csv").write_text("x", encoding="utf-8")
    monkeypatch.setattr("face_service.__main__.PASTA_DADOS", tmp_path)
    monkeypatch.setattr("face_service.__main__.RELATORIO_FRAUDE", tmp_path / "fraude.md")

    assert main(["limpar-medicao", "--forcar"]) == 0
    assert not (tmp_path / "medicao-fraude.csv").exists()
    assert "não foi registrada" in capsys.readouterr().out


@pytest.mark.parametrize("token", ["", "troque"])
def test_api_sem_token_de_servico_termina_antes_de_abrir_a_camera(monkeypatch, capsys, token):
    monkeypatch.setenv("BIOMETRIA_CHAVE", base64.b64encode(os.urandom(32)).decode())
    monkeypatch.setenv("SERVICE_TOKEN", token)
    monkeypatch.setattr("face_service.__main__.Camera", lambda **_: pytest.fail("abriu a câmera"))

    assert main(["api"]) == 1
    assert "SERVICE_TOKEN" in capsys.readouterr().err


def test_api_com_sqlite_no_env_termina_explicando_a_troca(monkeypatch, capsys):
    monkeypatch.setenv("BIOMETRIA_CHAVE", base64.b64encode(os.urandom(32)).decode())
    monkeypatch.setenv("SERVICE_TOKEN", "token-de-teste")
    monkeypatch.setenv("BIOMETRIA_BANCO", "sqlite")
    monkeypatch.setattr("face_service.__main__.Camera", lambda **_: pytest.fail("abriu a câmera"))
    monkeypatch.setattr("face_service.__main__.RepositorioPostgres", lambda *_: pytest.fail("abriu o banco"))

    assert main(["api"]) == 1
    assert "BIOMETRIA_BANCO=postgres" in capsys.readouterr().err


def test_api_abre_o_postgres_com_a_url_e_a_senha_do_env(monkeypatch):
    from face_service.__main__ import abrir_repositorio
    from face_service.config import Config

    abertos = []
    monkeypatch.setattr("face_service.__main__.RepositorioPostgres",
                        lambda url, senha, _cifrador: abertos.append((url, senha)) or "postgres")
    chave = base64.b64encode(os.urandom(32)).decode()

    assert abrir_repositorio(Config.de_ambiente({"BIOMETRIA_CHAVE": chave, "BIOMETRIA_DB_PASSWORD": "s"})) == "postgres"
    assert abertos == [("postgresql://biometria_app@127.0.0.1:5450/academia", "s")]
