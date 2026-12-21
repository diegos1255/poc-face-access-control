"""REQ-11: vetores no PostgreSQL (esquema biometria, usuário biometria_app), com o mesmo init.sh do compose.

Sem Docker estes testes FALHAM (não são pulados): o repositório de produção é este.
"""

import os
import uuid
from pathlib import Path

import numpy as np
import psycopg
import pytest

from face_service.cripto import CifradorDeVetor
from face_service.repositorio import BiometriaJaCadastrada, VetoresIlegiveis
from face_service.repositorio_postgres import RepositorioPostgres
from tests.test_repositorio import CifradorQueFalhaNo, vetores

INIT_SH = Path(__file__).resolve().parents[2] / "docker" / "postgres" / "init.sh"
SENHA = "biometria-teste-123"
CHAVE = os.urandom(32)
MARIA = "6b1f8f4e-2c1a-4a51-9d1e-0c9d5e7a1b23"


@pytest.fixture(scope="module")
def postgres():
    from testcontainers.community.postgres import PostgresContainer

    try:
        container = (
            PostgresContainer("postgres:17", username="postgres", password="postgres-teste", dbname="postgres")
            .with_env("ACADEMIA_DB_PASSWORD", "academia-teste-123")
            .with_env("BIOMETRIA_DB_PASSWORD", SENHA)
            .with_volume_mapping(str(INIT_SH), "/docker-entrypoint-initdb.d/init.sh", "ro")
        )
        container.start()
    except Exception as erro:  # noqa: BLE001 - qualquer falha do Docker vira a mesma mensagem
        pytest.fail(f"Docker indisponível: {type(erro).__name__}. Ligue o Docker Desktop.")
    yield container
    container.stop()


@pytest.fixture
def url(postgres):
    return f"postgresql://biometria_app@{postgres.get_container_host_ip()}:{postgres.get_exposed_port(5432)}/academia"


@pytest.fixture
def repo(url):
    repositorio = RepositorioPostgres(url, SENHA, CifradorDeVetor(CHAVE))
    with repositorio._con.cursor() as cursor:  # cada teste começa vazio
        cursor.execute("DELETE FROM vetor")
    repositorio._con.commit()
    yield repositorio
    repositorio.fechar()


def test_grava_5_vetores_cifrados_de_528_bytes_que_decifram_com_o_id_certo(repo, url):
    originais = vetores(5)

    repo.gravar(MARIA, originais)

    with psycopg.connect(url, password=SENHA) as conexao:
        linhas = conexao.execute("SELECT aluno_id, vetor_cifrado, nonce FROM biometria.vetor").fetchall()
    assert len(linhas) == 5
    cifrador = CifradorDeVetor(CHAVE)
    decifrados = []
    for aluno_id, cifrado, nonce in linhas:
        assert str(aluno_id) == MARIA
        assert len(cifrado) == 528
        assert len(nonce) == 12
        assert bytes(cifrado[:512]) not in {v.tobytes() for v in originais}
        decifrados.append(np.frombuffer(cifrador.decifrar(bytes(nonce), bytes(cifrado), MARIA), dtype=np.float32))
    assert {d.tobytes() for d in decifrados} == {v.tobytes() for v in originais}


def test_reiniciado_carrega_os_5_vetores_e_conta_1_aluno(repo, url):
    repo.gravar(MARIA, vetores(5))
    repo.fechar()

    novo = RepositorioPostgres(url, SENHA, CifradorDeVetor(CHAVE))
    try:
        carregados = novo.carregar()
        assert len(carregados) == 5
        assert {a for a, _ in carregados} == {MARIA}
        assert novo.contagem() == (1, 5)
        assert novo.apelidos() == {}
    finally:
        novo.fechar()


def test_sem_substituir_recusa_e_com_substituir_troca_na_mesma_transacao(repo):
    repo.gravar(MARIA, vetores(5, semente=1))

    with pytest.raises(BiometriaJaCadastrada):
        repo.gravar(MARIA, vetores(5, semente=2))
    repo.gravar(MARIA, vetores(3, semente=2), substituir=True)

    assert repo.contagem() == (1, 3)


def test_falha_no_meio_do_cadastro_nao_grava_nada(url):
    repo = RepositorioPostgres(url, SENHA, CifradorQueFalhaNo(CHAVE, falhar_em=3))
    try:
        repo.apagar(MARIA)
        with pytest.raises(OSError):
            repo.gravar(MARIA, vetores(5))
        assert repo.tem(MARIA) is False
    finally:
        repo.fechar()


def test_apagar_e_idempotente(repo):
    repo.gravar(MARIA, vetores(5))

    assert repo.apagar(MARIA) == 5
    assert repo.apagar(MARIA) == 0
    assert repo.tem(MARIA) is False


def test_id_vai_canonico(repo):
    repo.gravar(MARIA.upper(), vetores(2))

    assert repo.tem(MARIA)
    assert repo.carregar()[0][0] == MARIA


def test_chave_errada_nao_sobe(repo, url):
    repo.gravar(MARIA, vetores(2))

    outro = RepositorioPostgres(url, SENHA, CifradorDeVetor(os.urandom(32)))
    try:
        with pytest.raises(VetoresIlegiveis, match="2 vetor"):
            outro.carregar()
    finally:
        outro.fechar()


def test_biometria_app_nao_le_o_esquema_da_academia(url):
    with (
        psycopg.connect(url, password=SENHA) as conexao,
        pytest.raises(psycopg.errors.InsufficientPrivilege, match="permission denied"),
    ):
        conexao.execute("SELECT * FROM academia.aluno")


def test_id_aleatorio_nao_existe(repo):
    assert repo.tem(str(uuid.uuid4())) is False
