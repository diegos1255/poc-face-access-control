import importlib.util
from pathlib import Path

from face_service.medicao import TentativaFraude, gravar_csv_fraude

SCRIPT = Path(__file__).resolve().parents[1] / "scripts" / "medir_fraude.py"


def carregar_script():
    spec = importlib.util.spec_from_file_location("medir_fraude", SCRIPT)
    modulo = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(modulo)
    return modulo


def test_relatorio_grava_o_markdown(tmp_path):
    csv, saida = tmp_path / "fraude.csv", tmp_path / "fraude.md"
    gravar_csv_fraude(
        csv,
        [TentativaFraude("real", (0.9, 0.9, 0.9), 0.8, 3), TentativaFraude("foto-celular", (0.2, 0.2, 0.2), 0.8, 3)],
    )

    codigo = carregar_script().main(["relatorio", "--consentiram", "1", "--csv", str(csv), "--saida", str(saida)])

    assert codigo == 0
    assert "foto no celular" in saida.read_text(encoding="utf-8")


def test_relatorio_sem_csv_explica(tmp_path, capsys):
    assert carregar_script().main(["relatorio", "--consentiram", "1", "--csv", str(tmp_path / "nao.csv")]) == 1
    assert "coletar" in capsys.readouterr().err


def test_valores_da_tentativa_em_andamento_zeram_quando_o_rosto_some():
    tentativa = carregar_script().TentativaEmAndamento(limiar=0.8, quadros_reais=3, fim=10.0)

    tentativa.registrar(0.85)
    tentativa.registrar(0.82)
    tentativa.registrar(None)

    assert tentativa.valores == [0.85, 0.82, None]
    assert tentativa.estado() == "SEM_DECISAO"
    tentativa.registrar(0.9)
    tentativa.registrar(0.9)
    assert tentativa.estado() == "SEM_DECISAO"
    tentativa.registrar(0.9)
    assert tentativa.estado() == "REAL"


def test_tipo_invalido_e_recusado():
    import pytest

    with pytest.raises(SystemExit):
        carregar_script().main(["coletar", "--tipo", "mascara"])
