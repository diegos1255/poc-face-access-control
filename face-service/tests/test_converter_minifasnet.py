import hashlib
import importlib.util
from pathlib import Path

import pytest

SCRIPT = Path(__file__).resolve().parents[1] / "scripts" / "converter_minifasnet.py"


def carregar_script():
    spec = importlib.util.spec_from_file_location("converter_minifasnet", SCRIPT)
    modulo = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(modulo)
    return modulo


def test_remove_o_prefixo_do_data_parallel():
    script = carregar_script()

    assert list(script.remover_prefixo_module({"module.conv1.weight": 1, "fc.bias": 2})) == ["conv1.weight", "fc.bias"]


def test_arquivo_com_sha_diferente_e_recusado_e_nao_e_gravado(tmp_path):
    script = carregar_script()

    with pytest.raises(script.ArquivoCorrompido):
        script.baixar_conferido("http://x", "0" * 64, tmp_path / "a.pth", baixar=lambda _url: b"outro")

    assert not (tmp_path / "a.pth").exists()


def test_arquivo_com_sha_certo_e_gravado(tmp_path):
    script = carregar_script()
    conteudo = b"pesos"

    destino = script.baixar_conferido(
        "http://x", hashlib.sha256(conteudo).hexdigest(), tmp_path / "a.pth", baixar=lambda _url: conteudo
    )

    assert destino.read_bytes() == conteudo


def test_kernel_da_ultima_convolucao_para_80x80():
    assert carregar_script().KERNEL_CONV6 == (5, 5)
