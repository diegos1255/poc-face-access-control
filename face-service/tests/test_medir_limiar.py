import importlib.util
from pathlib import Path

import numpy as np
import pytest

from face_service.medicao import Passagem, gravar_csv

SCRIPT = Path(__file__).resolve().parents[1] / "scripts" / "medir_limiar.py"


def carregar_script():
    spec = importlib.util.spec_from_file_location("medir_limiar", SCRIPT)
    modulo = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(modulo)
    return modulo


def test_relatorio_grava_o_markdown_e_termina_com_0(tmp_path, capsys):
    csv, saida = tmp_path / "limiar.csv", tmp_path / "limiar.md"
    gravar_csv(csv, [Passagem("p01", True, 0.7, 0.2, 90.0, "clara"), Passagem("p02", False, None, 0.38, 80.0, "pouca")])

    codigo = carregar_script().main(["relatorio", "--consentiram", "2", "--csv", str(csv), "--saida", str(saida)])

    assert codigo == 0
    assert "Limiar escolhido: **0,41**" in saida.read_text(encoding="utf-8")
    assert "LIMIAR_SEMELHANCA=0.41" in capsys.readouterr().out


def test_relatorio_sem_limiar_seguro_termina_com_2(tmp_path):
    csv, saida = tmp_path / "limiar.csv", tmp_path / "limiar.md"
    gravar_csv(csv, [Passagem("p01", True, 0.7, 0.59, 90.0, "clara")])

    codigo = carregar_script().main(["relatorio", "--consentiram", "1", "--csv", str(csv), "--saida", str(saida)])

    assert codigo == 2
    assert "sem limiar seguro na faixa 0,30–0,60" in saida.read_text(encoding="utf-8")


def test_relatorio_sem_csv_explica(tmp_path, capsys):
    codigo = carregar_script().main(["relatorio", "--consentiram", "1", "--csv", str(tmp_path / "nao.csv")])

    assert codigo == 1
    assert "coletar" in capsys.readouterr().err


def test_semelhancas_certa_e_errada_por_pessoa():
    script = carregar_script()
    eixo = np.eye(128, dtype=np.float32)
    vetores = [("eu", eixo[0]), ("eu", 0.6 * eixo[0] + 0.8 * eixo[1]), ("outro", 0.3 * eixo[0] + np.sqrt(0.91) * eixo[2])]

    certa, errada = script.semelhancas(eixo[0], vetores, "eu")

    assert certa == pytest.approx(1.0)
    assert errada == pytest.approx(0.3, abs=1e-6)


def test_pessoa_nao_cadastrada_so_tem_semelhanca_errada():
    script = carregar_script()
    eixo = np.eye(128, dtype=np.float32)

    certa, errada = script.semelhancas(eixo[0], [("outro", eixo[1])], None)

    assert certa is None
    assert errada == pytest.approx(0.0)


def test_sem_ninguem_cadastrado_nao_ha_semelhanca():
    assert carregar_script().semelhancas(np.eye(128, dtype=np.float32)[0], [], None) == (None, None)


def test_relatorio_com_csv_so_com_cabecalho_explica(tmp_path, capsys):
    csv = tmp_path / "limiar.csv"
    csv.write_text("pessoa,cadastrada,semelhanca_certa,semelhanca_errada,tempo_ms,luz\n", encoding="utf-8")

    codigo = carregar_script().main(["relatorio", "--consentiram", "1", "--csv", str(csv), "--saida", str(tmp_path / "x.md")])

    assert codigo == 1
    assert "nenhuma passagem" in capsys.readouterr().err


def test_situacao_informada_precisa_bater_com_o_banco():
    script = carregar_script()

    assert script.conferir_situacao("p01", cadastrada=True, proprio_id="id", apelidos=["p01"]) is None
    assert script.conferir_situacao("p09", cadastrada=False, proprio_id=None, apelidos=["p01"]) is None
    erro = script.conferir_situacao("p1", cadastrada=True, proprio_id=None, apelidos=["p01", "p02"])
    assert "p1 não está cadastrada" in erro and "p01, p02" in erro
    assert "já está cadastrada" in script.conferir_situacao("p01", cadastrada=False, proprio_id="id", apelidos=["p01"])


def test_coletar_exige_dizer_se_a_pessoa_e_cadastrada():
    with pytest.raises(SystemExit):
        carregar_script().main(["coletar", "--pessoa", "p01", "--luz", "clara"])
