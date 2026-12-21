from decimal import Decimal

import pytest

from face_service.medicao import (
    Passagem,
    TentativaFraude,
    decidir_tentativa,
    escolher_limiar,
    gerar_relatorio,
    gerar_relatorio_fraude,
    gravar_csv,
    gravar_csv_fraude,
    ler_csv,
    ler_csv_fraude,
    limpar_medicao,
    percentil,
    registrar_limpeza,
    taxas,
)

CERTAS = [0.70, 0.65, 0.40]
ERRADAS = [0.20, 0.38]


def test_taxas_em_0_39():
    resultado = taxas(CERTAS, ERRADAS, Decimal("0.39"))

    assert (resultado.libera_errado, resultado.total_errado) == (0, 2)
    assert (resultado.barra_certo, resultado.total_certo) == (0, 3)
    assert resultado.pct_libera_errado == Decimal("0.0")
    assert resultado.pct_barra_certo == Decimal("0.0")


def test_taxas_em_0_45_barra_1_de_3():
    resultado = taxas(CERTAS, ERRADAS, Decimal("0.45"))

    assert (resultado.barra_certo, resultado.total_certo) == (1, 3)
    assert resultado.pct_barra_certo == Decimal("33.3")


def test_limiar_e_inclusivo_na_taxa():
    resultado = taxas([0.40], [0.40], Decimal("0.40"))

    assert resultado.barra_certo == 0
    assert resultado.libera_errado == 1


def test_escolhe_maior_errada_mais_margem_arredondada_para_cima():
    assert escolher_limiar([0.20, 0.38]) == Decimal("0.41")


def test_arredonda_para_cima_no_passo_de_0_01():
    assert escolher_limiar([0.381]) == Decimal("0.42")


def test_maior_errada_baixa_fica_no_inicio_da_faixa():
    assert escolher_limiar([0.10]) == Decimal("0.30")


def test_sem_limiar_seguro_na_faixa():
    assert escolher_limiar([0.59]) is None


def test_percentil_95():
    assert percentil([float(v) for v in range(1, 101)], 95) == pytest.approx(95.05)
    assert percentil([80.0], 95) == 80.0


def passagens() -> list[Passagem]:
    return [
        Passagem("p01", True, 0.70, 0.20, 90.0, "clara"),
        Passagem("p01", True, 0.65, None, 110.0, "clara"),
        Passagem("p02", True, 0.40, 0.10, 100.0, "pouca"),
        Passagem("p03", False, None, 0.38, 95.0, "clara"),
    ]


def test_csv_ida_e_volta(tmp_path):
    arquivo = tmp_path / "limiar.csv"

    gravar_csv(arquivo, passagens()[:2])
    gravar_csv(arquivo, passagens()[2:])

    assert ler_csv(arquivo) == passagens()


def test_relatorio_tem_o_que_a_spec_pede_e_nenhum_apelido():
    texto, limiar = gerar_relatorio(passagens(), consentiram=3)

    assert limiar == Decimal("0.41")
    assert "Pessoas: 3 (2 cadastradas, 1 não cadastradas)" in texto
    assert "Passagens: 4" in texto
    assert "Consentiram: 3" in texto
    assert "| 0,41 |" in texto
    assert "Limiar escolhido: **0,41**" in texto
    assert "média 98,8 ms" in texto
    assert "clara: 3" in texto and "pouca: 1" in texto
    assert "p01" not in texto and "p03" not in texto


def test_relatorio_sem_limiar_seguro():
    ruins = [Passagem("p01", True, 0.70, 0.59, 90.0, "clara")]

    texto, limiar = gerar_relatorio(ruins, consentiram=1)

    assert limiar is None
    assert "sem limiar seguro na faixa 0,30–0,60" in texto


def test_limpar_medicao_apaga_o_sqlite_e_os_csvs(tmp_path):
    for nome in ("biometria.db", "limiar.csv", "fraude.csv"):
        (tmp_path / nome).write_bytes(b"x")
    (tmp_path / "leia-me.txt").write_text("fica")

    apagados = limpar_medicao(tmp_path)

    assert sorted(a.name for a in apagados) == ["biometria.db", "fraude.csv", "limiar.csv"]
    assert [a.name for a in tmp_path.iterdir()] == ["leia-me.txt"]


def test_limpar_medicao_sem_pasta_nao_falha(tmp_path):
    assert limpar_medicao(tmp_path / "nao-existe") == []


def test_sem_comparacoes_erradas_nao_escolhe_limiar():
    assert escolher_limiar([]) is None


def test_relatorio_sem_erradas_diz_o_motivo():
    texto, limiar = gerar_relatorio([Passagem("p01", True, 0.7, None, 90.0, "clara")], consentiram=1)

    assert limiar is None
    assert "sem comparações com pessoas erradas" in texto


def test_relatorio_sem_passagens_e_recusado():
    with pytest.raises(ValueError, match="nenhuma passagem"):
        gerar_relatorio([], consentiram=0)


def test_relatorio_avisa_amostra_menor_que_a_pedida():
    texto, _ = gerar_relatorio(passagens(), consentiram=3)

    assert "Atenção" in texto
    assert "menos de 2 pessoas não cadastradas" in texto
    assert "menos de 10 passagens" in texto


def test_csv_guarda_a_semelhanca_com_6_casas(tmp_path):
    arquivo = tmp_path / "limiar.csv"
    gravar_csv(arquivo, [Passagem("p01", False, None, 0.380041, 90.0, "clara")])

    assert ler_csv(arquivo)[0].semelhanca_errada == 0.380041


def test_limpar_medicao_apaga_tambem_o_journal_do_sqlite(tmp_path):
    for nome in ("biometria.db", "biometria.db-journal", "biometria.db-wal", "biometria.db-shm"):
        (tmp_path / nome).write_bytes(b"x")

    limpar_medicao(tmp_path)

    assert list(tmp_path.iterdir()) == []


# ---- medição de fraude (REQ-06) -------------------------------------------------------------------------

REAL3 = (0.95, 0.93, 0.91)
FALSO3 = (0.20, 0.30, 0.10)


def tentativa(tipo: str, valores: tuple, limiar: float = 0.80, quadros: int = 3) -> TentativaFraude:
    return TentativaFraude(tipo, valores, limiar, quadros)


def test_decide_a_tentativa_com_a_regra_da_catraca():
    assert decidir_tentativa(REAL3, 0.80, 3) == "REAL"
    assert decidir_tentativa(FALSO3, 0.80, 3) == "FRAUDE"
    assert decidir_tentativa((0.95, 0.42, 0.93), 0.80, 3) == "SEM_DECISAO"


def test_quadro_sem_rosto_recomeca_a_sequencia_como_na_catraca():
    assert decidir_tentativa((0.85, 0.82, None, 0.81), 0.80, 3) == "SEM_DECISAO"
    assert decidir_tentativa((0.2, 0.3, None, 0.1), 0.80, 3) == "SEM_DECISAO"


def tentativas() -> list[TentativaFraude]:
    return (
        [tentativa("real", REAL3)] * 18
        + [tentativa("real", FALSO3)] * 2
        + [tentativa("foto-celular", FALSO3)] * 19
        + [tentativa("foto-celular", (0.85, 0.85, 0.85))]
        + [tentativa("foto-impressa", FALSO3)] * 20
        + [tentativa("video-celular", (0.9, 0.5, 0.9, 0.5))] * 5
        + [tentativa("video-celular", REAL3)] * 15
    )


def test_relatorio_separa_fraude_detectada_sem_decisao_e_passaram():
    texto = gerar_relatorio_fraude(tentativas(), consentiram=1)

    assert "| foto no celular | 20 | 19 (95,0%) | 0 (0,0%) | 1 (5,0%) |" in texto
    assert "| foto impressa | 20 | 20 (100,0%) | 0 (0,0%) | 0 (0,0%) |" in texto
    assert "| vídeo no celular | 20 | 0 (0,0%) | 5 (25,0%) | 15 (75,0%) |" in texto
    assert "Pessoa real barrada por engano (fraude detectada): 2 de 20 (10,0%)" in texto
    assert "Limiar de vivacidade na coleta: 0,80" in texto
    assert "Quadros reais seguidos na coleta: 3" in texto
    assert "Consentiram: 1" in texto
    assert "limpar-medicao" in texto


def test_relatorio_recalcula_para_outros_limiares_com_os_valores_gravados():
    texto = gerar_relatorio_fraude(tentativas(), consentiram=1)

    def linha(limiar: str) -> str:
        return next(linha for linha in texto.splitlines() if linha.startswith(f"| {limiar} |"))

    # no limiar da coleta passam 16 fraudes (1 foto no celular de 0,85 e 15 vídeos);
    # em 0,90 a foto de 0,85 deixa de passar; em 0,95 nenhuma passa e a pessoa real (0,93) também é barrada
    assert "| 16 de 60 (26,7%) |" in linha("0,80")
    assert "| 15 de 60 (25,0%) |" in linha("0,90")
    assert "| 0 de 60 (0,0%) |" in linha("0,95")


def test_relatorio_avisa_tipo_com_menos_de_20_tentativas():
    texto = gerar_relatorio_fraude([tentativa("real", REAL3)] * 12, consentiram=1)

    assert "Atenção" in texto
    assert "pessoa real: 12 de 20" in texto


def test_relatorio_avisa_coleta_com_limiares_diferentes():
    texto = gerar_relatorio_fraude([tentativa("real", REAL3), tentativa("real", REAL3, limiar=0.9)], consentiram=1)

    assert "limiares diferentes na coleta" in texto


def test_tentativa_sem_rosto_aparece_a_parte():
    texto = gerar_relatorio_fraude([tentativa("foto-impressa", (None, None))], consentiram=1)

    assert "Tentativas sem rosto detectado: 1" in texto


def test_relatorio_de_fraude_sem_tentativas_e_recusado():
    with pytest.raises(ValueError, match="nenhuma tentativa"):
        gerar_relatorio_fraude([], consentiram=1)


def test_csv_de_fraude_ida_e_volta(tmp_path):
    arquivo = tmp_path / "fraude.csv"
    lista = [tentativa("real", (0.912345, None, 0.8)), tentativa("foto-celular", FALSO3, limiar=0.9, quadros=4)]
    gravar_csv_fraude(arquivo, lista[:1])
    gravar_csv_fraude(arquivo, lista[1:])

    assert ler_csv_fraude(arquivo) == lista


def test_registrar_limpeza_acrescenta_a_confirmacao_no_relatorio(tmp_path):
    relatorio = tmp_path / "fraude.md"
    relatorio.write_text("# Fraude\n", encoding="utf-8")

    assert registrar_limpeza(relatorio, 3, "2026-12-21 10:00") is True
    assert relatorio.read_text(encoding="utf-8").endswith(
        "- `limpar-medicao` rodou em 2026-12-21 10:00: 3 arquivo(s) apagado(s).\n"
    )


def test_registrar_limpeza_sem_relatorio_avisa_e_nao_cria_arquivo(tmp_path):
    assert registrar_limpeza(tmp_path / "fraude.md", 3, "2026-12-21 10:00") is False
    assert not (tmp_path / "fraude.md").exists()
