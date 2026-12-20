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

