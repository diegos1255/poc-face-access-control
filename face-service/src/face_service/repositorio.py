"""Repositório dos vetores do rosto, cifrados (CMP-06). SQLite nas F3 a F8."""

import sqlite3
import uuid
from collections.abc import Sequence
from datetime import UTC, datetime
from pathlib import Path

import numpy as np
from cryptography.exceptions import InvalidTag

from face_service.cripto import CifradorDeVetor, id_canonico

MIGRACAO = Path(__file__).resolve().parents[2] / "migrations" / "V1__biometria.sql"
PASTA_DADOS = Path(__file__).resolve().parents[2] / "dados"
BANCO_PADRAO = PASTA_DADOS / "biometria.db"
DIMENSAO = 128

# Só para as pessoas de teste e da medição (comando cadastrar): liga o apelido ao id. Fica só no SQLite, que o
# limpar-medicao apaga inteiro (REQ-05). Para as pessoas da medição, use apelidos genéricos (p01, p02...).
TABELA_PESSOA_DE_TESTE = """
CREATE TABLE IF NOT EXISTS pessoa_teste (
    aluno_id TEXT PRIMARY KEY,
    apelido  TEXT NOT NULL UNIQUE
)
"""


def normalizar_apelido(apelido: str) -> str:
    """`Diego` e ` diego ` são a mesma pessoa de teste."""
    return apelido.strip().casefold()


class BiometriaJaCadastrada(Exception):
    pass


class VetoresIlegiveis(Exception):
    pass


class RepositorioDeVetores:
    def __init__(self, caminho: Path, cifrador: CifradorDeVetor):
        caminho.parent.mkdir(parents=True, exist_ok=True)
        self._cifrador = cifrador
        # a API usa o repositório de várias threads, sempre uma por vez (trava do ServicoDeRostos)
        self._conexao = sqlite3.connect(caminho, check_same_thread=False)
        self._conexao.executescript(MIGRACAO.read_text(encoding="utf-8") + ";" + TABELA_PESSOA_DE_TESTE)

    def gravar(self, aluno_id: str, vetores: Sequence[np.ndarray], substituir: bool = False) -> int:
        """Grava os vetores de um cadastro numa transação só: ou todos, ou nenhum."""
        with self._conexao:
            return self._gravar(id_canonico(aluno_id), vetores, substituir)

    def gravar_pessoa_de_teste(self, apelido: str, vetores: Sequence[np.ndarray], substituir: bool = False) -> str:
        apelido = normalizar_apelido(apelido)
        existente = self.id_do_apelido(apelido)
        aluno_id = existente or str(uuid.uuid4())
        try:
            with self._conexao:
                self._gravar(aluno_id, vetores, substituir)
                if existente is None:
                    # INSERT simples: outro cadastro do mesmo apelido no meio do caminho desfaz este inteiro
                    self._conexao.execute(
                        "INSERT INTO pessoa_teste (aluno_id, apelido) VALUES (?, ?)", (aluno_id, apelido)
                    )
        except sqlite3.IntegrityError:
            raise BiometriaJaCadastrada(apelido) from None
        return aluno_id

    def carregar(self) -> list[tuple[str, np.ndarray]]:
        linhas = self._conexao.execute("SELECT aluno_id, vetor_cifrado, nonce FROM vetor ORDER BY rowid").fetchall()
        carregados, falhas = [], 0
        for aluno_id, cifrado, nonce in linhas:
            try:
                dado = self._cifrador.decifrar(bytes(nonce), bytes(cifrado), aluno_id)
            except InvalidTag:
                falhas += 1
                continue
            carregados.append((aluno_id, np.frombuffer(dado, dtype=np.float32).copy()))
        if falhas:
            raise VetoresIlegiveis(f"{falhas} vetor(es) não puderam ser decifrados; confira a BIOMETRIA_CHAVE")
        return carregados

    def tem(self, aluno_id: str) -> bool:
        sql = "SELECT 1 FROM vetor WHERE aluno_id = ? LIMIT 1"
        return self._conexao.execute(sql, (id_canonico(aluno_id),)).fetchone() is not None

    def apagar(self, aluno_id: str) -> int:
        with self._conexao:
            return self._conexao.execute("DELETE FROM vetor WHERE aluno_id = ?", (id_canonico(aluno_id),)).rowcount

    def contagem(self) -> tuple[int, int]:
        """(alunos com vetor, vetores dos alunos), sem as pessoas de teste do comando cadastrar."""
        sql = (
            "SELECT COUNT(DISTINCT aluno_id), COUNT(*) FROM vetor "
            "WHERE aluno_id NOT IN (SELECT aluno_id FROM pessoa_teste)"
        )
        alunos, vetores = self._conexao.execute(sql).fetchone()
        return alunos, vetores

    def id_do_apelido(self, apelido: str) -> str | None:
        sql = "SELECT aluno_id FROM pessoa_teste WHERE apelido = ?"
        linha = self._conexao.execute(sql, (normalizar_apelido(apelido),)).fetchone()
        return linha[0] if linha else None

    def apelidos(self) -> dict[str, str]:
        return dict(self._conexao.execute("SELECT aluno_id, apelido FROM pessoa_teste").fetchall())

    def fechar(self) -> None:
        self._conexao.close()

    def _gravar(self, aluno_id: str, vetores: Sequence[np.ndarray], substituir: bool) -> int:
        for vetor in vetores:
            if vetor.shape != (DIMENSAO,):
                raise ValueError(f"o vetor precisa ter {DIMENSAO} posições (veio {vetor.shape})")
        if self.tem(aluno_id):
            if not substituir:
                raise BiometriaJaCadastrada(aluno_id)
            self._conexao.execute("DELETE FROM vetor WHERE aluno_id = ?", (aluno_id,))
        agora = datetime.now(UTC).isoformat()
        for vetor in vetores:
            nonce, cifrado = self._cifrador.cifrar(vetor.astype(np.float32).tobytes(), aluno_id)
            self._conexao.execute(
                "INSERT INTO vetor (id, aluno_id, vetor_cifrado, nonce, criado_em) VALUES (?, ?, ?, ?, ?)",
                (str(uuid.uuid4()), aluno_id, cifrado, nonce, agora),
            )
        return len(vetores)
