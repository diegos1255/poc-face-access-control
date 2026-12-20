import importlib.util
import urllib.error
from pathlib import Path

from face_service.modelos import ModeloCorrompido

SCRIPT = Path(__file__).resolve().parents[1] / "scripts" / "baixar_modelos.py"


def carregar_script():
    spec = importlib.util.spec_from_file_location("baixar_modelos", SCRIPT)
    modulo = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(modulo)
    return modulo


def test_modelo_corrompido_termina_com_codigo_1_e_mensagem(monkeypatch, capsys):
    script = carregar_script()

    def falhar(_pasta):
        raise ModeloCorrompido("modelo corrompido: x.onnx")

    monkeypatch.setattr(script, "baixar_todos", falhar)

    assert script.main() == 1
    assert "modelo corrompido: x.onnx" in capsys.readouterr().err


def test_sem_internet_termina_com_codigo_1_e_orientacao(monkeypatch, capsys):
    script = carregar_script()

    def sem_rede(_pasta):
        raise urllib.error.URLError("sem conexão")

    monkeypatch.setattr(script, "baixar_todos", sem_rede)

    assert script.main() == 1
    assert "confira a internet e rode de novo" in capsys.readouterr().err
