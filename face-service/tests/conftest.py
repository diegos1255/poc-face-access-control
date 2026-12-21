import pytest


@pytest.fixture(autouse=True)
def relatorios_em_pasta_temporaria(monkeypatch, tmp_path):
    """Nenhum teste escreve nos relatórios de verdade em docs/medicoes/."""
    monkeypatch.setattr("face_service.__main__.RELATORIO_FRAUDE", tmp_path / "fraude.md", raising=False)
