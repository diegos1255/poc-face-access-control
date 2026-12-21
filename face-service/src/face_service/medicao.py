"""Medição do erro e escolha do limiar de semelhança (REQ-05).

As contas de limiar usam Decimal (centésimos exatos), nunca float.
"""

import csv
from collections import Counter
from collections.abc import Sequence
from dataclasses import dataclass
from decimal import ROUND_CEILING, Decimal
from pathlib import Path

import numpy as np

from face_service.vivacidade import FRAUDE, REAL, SequenciaDeVivacidade

FAIXA_MINIMA = Decimal("0.30")
FAIXA_MAXIMA = Decimal("0.60")
PASSO = Decimal("0.01")
MARGEM = Decimal("0.03")
SEM_LIMIAR_SEGURO = "sem limiar seguro na faixa 0,30–0,60"
SEM_ERRADAS = "sem comparações com pessoas erradas"
MINIMO_NAO_CADASTRADAS = 2
MINIMO_PASSAGENS_POR_PESSOA = 10
SUFIXOS_DA_MEDICAO = (".csv", ".db", ".db-journal", ".db-wal", ".db-shm")
COLUNAS = ["pessoa", "cadastrada", "semelhanca_certa", "semelhanca_errada", "tempo_ms", "luz"]


@dataclass(frozen=True)
class Passagem:
    pessoa: str  # apelido genérico (p01...); fica só no CSV, que o limpar-medicao apaga
    cadastrada: bool
    semelhanca_certa: float | None  # melhor semelhança com os próprios vetores (só cadastradas)
    semelhanca_errada: float | None  # melhor semelhança com os vetores de outras pessoas
    tempo_ms: float
    luz: str  # "clara" ou "pouca"


@dataclass(frozen=True)
class Taxas:
    limiar: Decimal
    libera_errado: int
    total_errado: int
    barra_certo: int
    total_certo: int

    @property
    def pct_libera_errado(self) -> Decimal:
        return _pct(self.libera_errado, self.total_errado)

    @property
    def pct_barra_certo(self) -> Decimal:
        return _pct(self.barra_certo, self.total_certo)


def taxas(certas: Sequence[float], erradas: Sequence[float], limiar: Decimal) -> Taxas:
    """Libera errado: semelhança errada >= limiar. Barra certo: semelhança certa < limiar (limiar inclusivo)."""
    return Taxas(
        limiar=limiar,
        libera_errado=sum(1 for s in erradas if _dec(s) >= limiar),
        total_errado=len(erradas),
        barra_certo=sum(1 for s in certas if _dec(s) < limiar),
        total_certo=len(certas),
    )


def escolher_limiar(erradas: Sequence[float]) -> Decimal | None:
    """Maior semelhança errada + 0,03, arredondada para cima no passo de 0,01.

    None quando passa de 0,60 ou quando não há nenhuma comparação errada (sem evidência, sem limiar).
    """
    if not erradas:
        return None
    candidato = ((max(_dec(s) for s in erradas) + MARGEM) / PASSO).to_integral_value(ROUND_CEILING) * PASSO
    if candidato > FAIXA_MAXIMA:
        return None
    return max(candidato, FAIXA_MINIMA)


def percentil(valores: Sequence[float], p: float) -> float:
    return float(np.percentile(np.asarray(valores, dtype=float), p))


def gravar_csv(arquivo: Path, passagens: Sequence[Passagem]) -> None:
    """Acrescenta as passagens ao CSV (cria com cabeçalho se ainda não existe)."""
    arquivo.parent.mkdir(parents=True, exist_ok=True)
    novo = not arquivo.exists()
    with arquivo.open("a", newline="", encoding="utf-8") as saida:
        escritor = csv.writer(saida)
        if novo:
            escritor.writerow(COLUNAS)
        for p in passagens:
            escritor.writerow(
                [p.pessoa, int(p.cadastrada), _texto(p.semelhanca_certa), _texto(p.semelhanca_errada), p.tempo_ms, p.luz]
            )


def ler_csv(arquivo: Path) -> list[Passagem]:
    with arquivo.open(newline="", encoding="utf-8") as entrada:
        return [
            Passagem(
                pessoa=linha["pessoa"],
                cadastrada=linha["cadastrada"] == "1",
                semelhanca_certa=_numero(linha["semelhanca_certa"]),
                semelhanca_errada=_numero(linha["semelhanca_errada"]),
                tempo_ms=float(linha["tempo_ms"]),
                luz=linha["luz"],
            )
            for linha in csv.DictReader(entrada)
        ]


def gerar_relatorio(passagens: Sequence[Passagem], consentiram: int) -> tuple[str, Decimal | None]:
    """Markdown do docs/medicoes/limiar.md e o limiar escolhido (None = sem limiar seguro)."""
    if not passagens:
        raise ValueError("nenhuma passagem no CSV; rode o coletar")
    certas = [p.semelhanca_certa for p in passagens if p.semelhanca_certa is not None]
    erradas = [p.semelhanca_errada for p in passagens if p.semelhanca_errada is not None]
    pessoas = {p.pessoa: p.cadastrada for p in passagens}
    cadastradas = sum(pessoas.values())
    tempos = [p.tempo_ms for p in passagens]
    luz = Counter(p.luz for p in passagens)
    limiar = escolher_limiar(erradas)

    linhas = [
        "# Medição do limiar de semelhança (REQ-05)",
        "",
        "Gerado por `face-service/scripts/medir_limiar.py relatorio`. Sem nomes: as pessoas aparecem só como quantidade.",
        "",
        "## Amostra",
        "",
        f"- Pessoas: {len(pessoas)} ({cadastradas} cadastradas, {len(pessoas) - cadastradas} não cadastradas)",
        f"- Passagens: {len(passagens)}",
        f"- Consentiram: {consentiram}",
        f"- Comparações certas: {len(certas)}; erradas: {len(erradas)}",
        "- Condições de luz (passagens): " + ", ".join(f"{nome}: {qtd}" for nome, qtd in sorted(luz.items())),
        (
            f"- Tempo do quadro até a decisão: média {_br(sum(tempos) / len(tempos))} ms, "
            f"percentil 95 {_br(percentil(tempos, 95))} ms"
        ),
        "",
        *_avisos_da_amostra(passagens),
        "## Taxas por limiar",
        "",
        "| Limiar | Libera a pessoa errada | Barra a pessoa certa |",
        "|---|---|---|",
    ]
    centesimo = FAIXA_MINIMA
    while centesimo <= FAIXA_MAXIMA:
        t = taxas(certas, erradas, centesimo)
        linhas.append(
            f"| {_br(centesimo)} | {t.libera_errado} de {t.total_errado} ({_br(t.pct_libera_errado)}%) "
            f"| {t.barra_certo} de {t.total_certo} ({_br(t.pct_barra_certo)}%) |"
        )
        centesimo += PASSO
    linhas += ["", "## Resultado", ""]
    if limiar is None and not erradas:
        linhas.append(f"**{SEM_ERRADAS}**: colete passagens de pessoas não cadastradas antes de escolher o limiar.")
    elif limiar is None:
        linhas.append(f"**{SEM_LIMIAR_SEGURO}**: a maior semelhança errada mais a margem de 0,03 passa de 0,60.")
    else:
        t = taxas(certas, erradas, limiar)
        linhas += [
            (
                f"Limiar escolhido: **{_br(limiar)}** (maior semelhança errada {_br(max(erradas, default=0.0))} "
                "+ margem de 0,03, arredondado para cima)."
            ),
            "",
            (
                f"Nele, libera a pessoa errada em {_br(t.pct_libera_errado)}% e barra a pessoa certa em "
                f"{_br(t.pct_barra_certo)}% das passagens medidas."
            ),
        ]
    return "\n".join(linhas) + "\n", limiar


def limpar_medicao(pasta: Path) -> list[Path]:
    """Apaga o SQLite (com journal) e os CSVs da medição (D-8). Devolve o que apagou.

    Com o banco aberto por outro processo, o Windows lança PermissionError.
    """
    if not pasta.exists():
        return []
    apagados = [a for a in pasta.iterdir() if a.is_file() and a.name.endswith(SUFIXOS_DA_MEDICAO)]
    for arquivo in apagados:
        arquivo.unlink()
    return apagados


def _avisos_da_amostra(passagens: Sequence[Passagem]) -> list[str]:
    por_pessoa = Counter(p.pessoa for p in passagens)
    nao_cadastradas = {p.pessoa for p in passagens if not p.cadastrada}
    avisos = []
    if len(nao_cadastradas) < MINIMO_NAO_CADASTRADAS:
        avisos.append(f"- menos de {MINIMO_NAO_CADASTRADAS} pessoas não cadastradas ({len(nao_cadastradas)})")
    poucas = sum(1 for qtd in por_pessoa.values() if qtd < MINIMO_PASSAGENS_POR_PESSOA)
    if poucas:
        avisos.append(f"- {poucas} pessoa(s) com menos de {MINIMO_PASSAGENS_POR_PESSOA} passagens")
    if not avisos:
        return []
    return ["**Atenção: amostra menor que a pedida pelo REQ-05.**", "", *avisos, ""]


def _dec(valor: float) -> Decimal:
    return Decimal(str(valor))


def _pct(parte: int, total: int) -> Decimal:
    if total == 0:
        return Decimal("0.0")
    return (Decimal(parte) * 100 / Decimal(total)).quantize(Decimal("0.1"))


def _br(valor: float | Decimal) -> str:
    if isinstance(valor, Decimal):
        return str(valor).replace(".", ",")
    return f"{valor:.1f}".replace(".", ",")


def _texto(valor: float | None) -> str:
    return "" if valor is None else f"{valor:.6f}"


def _numero(texto: str) -> float | None:
    return None if texto == "" else float(texto)



# ---- medição de fraude (REQ-06) -------------------------------------------------------------------------

RAIZ_REPOSITORIO = Path(__file__).resolve().parents[3]
RELATORIO_FRAUDE = RAIZ_REPOSITORIO / "docs" / "medicoes" / "fraude.md"
CSV_FRAUDE = "medicao-fraude.csv"
TIPOS_DE_TENTATIVA = {
    "real": "pessoa real",
    "foto-celular": "foto no celular",
    "foto-impressa": "foto impressa",
    "video-celular": "vídeo no celular",
}
TENTATIVAS_POR_TIPO = 20
COLUNAS_FRAUDE = ["tipo", "limiar", "quadros_reais", "valores"]
SEM_ROSTO = "x"  # quadro da tentativa em que o detector não achou rosto
SEM_DECISAO = "SEM_DECISAO"
LIMIARES_CANDIDATOS = [Decimal("0.50") + Decimal("0.05") * i for i in range(10)]  # 0,50 a 0,95


@dataclass(frozen=True)
class TentativaFraude:
    tipo: str  # uma das chaves de TIPOS_DE_TENTATIVA
    valores: tuple[float | None, ...]  # vivacidade de cada quadro, na ordem; None = sem rosto
    limiar: float  # o da coleta
    quadros_reais: int  # o da coleta

    @property
    def resultado(self) -> str:
        return decidir_tentativa(self.valores, self.limiar, self.quadros_reais)


def decidir_tentativa(valores: Sequence[float | None], limiar: float, quadros_reais: int) -> str:
    """A mesma regra da catraca: N reais seguidos = REAL; 3 falsos seguidos = FRAUDE; quadro sem rosto recomeça."""
    sequencia = SequenciaDeVivacidade(limiar, quadros_reais)
    for valor in valores:
        if valor is None:
            sequencia.reiniciar()
            continue
        estado = sequencia.registrar(valor)
        if estado in (REAL, FRAUDE):
            return estado
    return SEM_DECISAO


def gravar_csv_fraude(arquivo: Path, tentativas: Sequence[TentativaFraude]) -> None:
    arquivo.parent.mkdir(parents=True, exist_ok=True)
    novo = not arquivo.exists()
    with arquivo.open("a", newline="", encoding="utf-8") as saida:
        escritor = csv.writer(saida)
        if novo:
            escritor.writerow(COLUNAS_FRAUDE)
        for t in tentativas:
            valores = ";".join(SEM_ROSTO if v is None else f"{v:.6f}" for v in t.valores)
            escritor.writerow([t.tipo, f"{t.limiar:.6f}", t.quadros_reais, valores])


def ler_csv_fraude(arquivo: Path) -> list[TentativaFraude]:
    with arquivo.open(newline="", encoding="utf-8") as entrada:
        return [
            TentativaFraude(
                tipo=linha["tipo"],
                valores=tuple(
                    None if v == SEM_ROSTO else float(v) for v in linha["valores"].split(";") if v != ""
                ),
                limiar=float(linha["limiar"]),
                quadros_reais=int(linha["quadros_reais"]),
            )
            for linha in csv.DictReader(entrada)
        ]


def gerar_relatorio_fraude(tentativas: Sequence[TentativaFraude], consentiram: int) -> str:
    """Markdown do docs/medicoes/fraude.md, com o limiar da coleta e o recálculo para outros limiares."""
    if not tentativas:
        raise ValueError("nenhuma tentativa no CSV; rode o coletar")
    por_tipo: dict[str, list[TentativaFraude]] = {tipo: [] for tipo in TIPOS_DE_TENTATIVA}
    for t in tentativas:
        por_tipo.setdefault(t.tipo, []).append(t)
    configuracoes = sorted({(t.limiar, t.quadros_reais) for t in tentativas})
    limiar, quadros = configuracoes[0]

    linhas = [
        "# Medição de fraude: foto, tela e vídeo (REQ-06)",
        "",
        "Gerado por `face-service/scripts/medir_fraude.py relatorio`.",
        "",
        f"- Limiar de vivacidade na coleta: {limiar:.2f}".replace(".", ","),
        f"- Quadros reais seguidos na coleta: {quadros}",
        f"- Consentiram: {consentiram}",
        f"- Tentativas sem rosto detectado: {sum(1 for t in tentativas if all(v is None for v in t.valores))}",
        "- O recorte usa a escala 2,7 do projeto original, calibrada para outro detector; aqui a caixa vem do YuNet.",
        "- \"Sem decisão\": a tentativa não fechou a sequência em 5 s (a catraca não tem esse limite).",
        "",
        *_avisos_fraude(por_tipo, configuracoes),
        "## Resultado por tipo (limiar da coleta)",
        "",
        "| Tipo | Tentativas | Fraude detectada | Sem decisão | Passaram (iriam ao 1:N) |",
        "|---|---|---|---|---|",
    ]
    for tipo, nome in TIPOS_DE_TENTATIVA.items():
        lista = por_tipo[tipo]
        contagem = Counter(t.resultado for t in lista)  # REAL, FRAUDE ou SEM_DECISAO
        total = len(lista)
        linhas.append(
            f"| {nome} | {total} | {_qtd_pct(contagem[FRAUDE], total)} | {_qtd_pct(contagem[SEM_DECISAO], total)} "
            f"| {_qtd_pct(contagem[REAL], total)} |"
        )
    reais = por_tipo["real"]
    barradas = sum(1 for t in reais if t.resultado == FRAUDE)
    linhas += [
        "",
        (
            f"Pessoa real barrada por engano (fraude detectada): {barradas} de {len(reais)} "
            f"({_br(_pct(barradas, len(reais)))}%)"
        ),
        "",
        "## Outros limiares (recalculado com os valores gravados, até onde a coleta foi)",
        "",
        "| Limiar | Fraudes que passaram | Pessoa real barrada (fraude detectada) |",
        "|---|---|---|",
    ]
    fraudes = [t for t in tentativas if t.tipo != "real"]
    for candidato in LIMIARES_CANDIDATOS:
        passaram = sum(1 for t in fraudes if decidir_tentativa(t.valores, float(candidato), quadros) == REAL)
        reais_barradas = sum(1 for t in reais if decidir_tentativa(t.valores, float(candidato), quadros) == FRAUDE)
        linhas.append(
            f"| {_br(candidato)} | {passaram} de {len(fraudes)} ({_br(_pct(passaram, len(fraudes)))}%) "
            f"| {reais_barradas} de {len(reais)} ({_br(_pct(reais_barradas, len(reais)))}%) |"
        )
    linhas += [
        "",
        "## Limpeza",
        "",
        "Ao fim da medição, rode `python -m face_service limpar-medicao`; o comando registra a limpeza aqui.",
        "",
    ]
    return "\n".join(linhas)


def registrar_limpeza(relatorio: Path, apagados: int, quando: str) -> bool:
    """Acrescenta ao relatório de fraude a confirmação da limpeza (REQ-06). False se o relatório não existe."""
    if not relatorio.exists():
        return False
    with relatorio.open("a", encoding="utf-8") as saida:
        saida.write(f"- `limpar-medicao` rodou em {quando}: {apagados} arquivo(s) apagado(s).\n")
    return True


def _avisos_fraude(por_tipo: dict[str, list[TentativaFraude]], configuracoes: list[tuple[float, int]]) -> list[str]:
    avisos = [
        f"- {TIPOS_DE_TENTATIVA[tipo]}: {len(lista)} de {TENTATIVAS_POR_TIPO} tentativas"
        for tipo, lista in por_tipo.items()
        if tipo in TIPOS_DE_TENTATIVA and len(lista) < TENTATIVAS_POR_TIPO
    ]
    if len(configuracoes) > 1:
        avisos.append(f"- limiares diferentes na coleta: {configuracoes}; a tabela usa o primeiro")
    if not avisos:
        return []
    return ["**Atenção: amostra diferente da pedida pelo REQ-06.**", "", *avisos, ""]


def _qtd_pct(quantidade: int, total: int) -> str:
    return f"{quantidade} ({_br(_pct(quantidade, total))}%)"
