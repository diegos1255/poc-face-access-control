"""Repositório dos vetores no PostgreSQL (CMP-06, a partir da F9): esquema biometria, usuário biometria_app.

Mesmo contrato do RepositorioDeVetores (SQLite), sem as pessoas de teste (D-8). A API usa o repositório de várias
threads, sempre uma por vez (trava do ServicoDeRostos); uma conexão só, refeita se cair.
"""

import uuid
from collections.abc import Sequence
from datetime import UTC, datetime

import numpy as np
import psycopg
from cryptography.exceptions import InvalidTag

from face_service.cripto import CifradorDeVetor, id_canonico
from face_service.repositorio import DIMENSAO, MIGRACAO, BiometriaJaCadastrada, VetoresIlegiveis


class RepositorioPostgres:
    def __init__(self, url: str, senha: str | None, cifrador: CifradorDeVetor):
        self._url, self._senha = url, senha
        self._cifrador = cifrador
        self._con = self._conectar()
        with self._con.transaction():
            self._con.execute(MIGRACAO.read_text(encoding="utf-8"))

    def _conectar(self) -> psycopg.Connection:
        return psycopg.connect(self._url, password=self._senha, connect_timeout=5,
                               options="-c search_path=biometria")

    def _conexao(self) -> psycopg.Connection:
        if self._con.closed or self._con.broken:
            self._con = self._conectar()
        return self._con

    def gravar(self, aluno_id: str, vetores: Sequence[np.ndarray], substituir: bool = False) -> int:
        """Grava os vetores de um cadastro numa transação só: ou todos, ou nenhum."""
        aluno_id = id_canonico(aluno_id)
        for vetor in vetores:
            if vetor.shape != (DIMENSAO,):
                raise ValueError(f"o vetor precisa ter {DIMENSAO} posições (veio {vetor.shape})")
        con = self._conexao()
        with con.transaction():
            if con.execute("SELECT 1 FROM vetor WHERE aluno_id = %s LIMIT 1", (aluno_id,)).fetchone():
                if not substituir:
                    raise BiometriaJaCadastrada(aluno_id)
                con.execute("DELETE FROM vetor WHERE aluno_id = %s", (aluno_id,))
            agora = datetime.now(UTC)
            for vetor in vetores:
                nonce, cifrado = self._cifrador.cifrar(vetor.astype(np.float32).tobytes(), aluno_id)
                con.execute(
                    "INSERT INTO vetor (id, aluno_id, vetor_cifrado, nonce, criado_em) VALUES (%s, %s, %s, %s, %s)",
                    (uuid.uuid4(), aluno_id, cifrado, nonce, agora),
                )
        return len(vetores)

    def carregar(self) -> list[tuple[str, np.ndarray]]:
        con = self._conexao()
        with con.transaction():
            linhas = con.execute("SELECT aluno_id, vetor_cifrado, nonce FROM vetor ORDER BY criado_em, id").fetchall()
        carregados, falhas = [], 0
        for aluno_id, cifrado, nonce in linhas:
            canonico = str(aluno_id)
            try:
                dado = self._cifrador.decifrar(bytes(nonce), bytes(cifrado), canonico)
            except InvalidTag:
                falhas += 1
                continue
            carregados.append((canonico, np.frombuffer(dado, dtype=np.float32).copy()))
        if falhas:
            raise VetoresIlegiveis(f"{falhas} vetor(es) não puderam ser decifrados; confira a BIOMETRIA_CHAVE")
        return carregados

    def tem(self, aluno_id: str) -> bool:
        con = self._conexao()
        with con.transaction():
            linha = con.execute("SELECT 1 FROM vetor WHERE aluno_id = %s LIMIT 1", (id_canonico(aluno_id),))
            return linha.fetchone() is not None

    def apagar(self, aluno_id: str) -> int:
        con = self._conexao()
        with con.transaction():
            return con.execute("DELETE FROM vetor WHERE aluno_id = %s", (id_canonico(aluno_id),)).rowcount

    def contagem(self) -> tuple[int, int]:
        con = self._conexao()
        with con.transaction():
            alunos, vetores = con.execute("SELECT COUNT(DISTINCT aluno_id), COUNT(*) FROM vetor").fetchone()
        return alunos, vetores

    def apelidos(self) -> dict[str, str]:
        return {}  # no PostgreSQL só há alunos do painel (D-8)

    def fechar(self) -> None:
        self._con.close()
