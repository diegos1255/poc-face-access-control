import os
import sqlite3
import uuid

import numpy as np
import pytest

from face_service.cripto import CifradorDeVetor
from face_service.repositorio import BiometriaJaCadastrada, RepositorioDeVetores, VetoresIlegiveis

CHAVE = os.urandom(32)
ALUNO = "a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11"


def vetores(n: int, semente: int = 1) -> list[np.ndarray]:
    gerador = np.random.default_rng(semente)
    return [gerador.standard_normal(128).astype(np.float32) for _ in range(n)]


class CifradorQueFalhaNo(CifradorDeVetor):
    def __init__(self, chave: bytes, falhar_em: int):
        super().__init__(chave)
        self.chamadas = 0
        self.falhar_em = falhar_em

    def cifrar(self, dado: bytes, dado_associado: str) -> tuple[bytes, bytes]:
        self.chamadas += 1
        if self.chamadas == self.falhar_em:
            raise OSError("disco cheio")
        return super().cifrar(dado, dado_associado)


@pytest.fixture
def banco(tmp_path):
    return tmp_path / "biometria.db"


def linhas(banco) -> list[tuple]:
    with sqlite3.connect(banco) as conexao:
        return conexao.execute("SELECT aluno_id, vetor_cifrado, nonce FROM vetor").fetchall()


def test_grava_5_vetores_cifrados_de_528_bytes(banco):
    originais = vetores(5)
    repositorio = RepositorioDeVetores(banco, CifradorDeVetor(CHAVE))

    repositorio.gravar(ALUNO, originais)

    gravadas = linhas(banco)
    assert len(gravadas) == 5
    for (aluno_id, cifrado, nonce), original in zip(gravadas, originais, strict=True):
        assert aluno_id == ALUNO
        assert len(cifrado) == 528
        assert len(nonce) == 12
        assert bytes(cifrado[:512]) != original.tobytes()


def test_decifra_exatamente_os_512_bytes_originais(banco):
    originais = vetores(5)
    RepositorioDeVetores(banco, CifradorDeVetor(CHAVE)).gravar(ALUNO, originais)

    carregados = RepositorioDeVetores(banco, CifradorDeVetor(CHAVE)).carregar()

    assert [aluno for aluno, _ in carregados] == [ALUNO] * 5
    assert [v.tobytes() for _, v in carregados] == [v.tobytes() for v in originais]


def test_id_e_gravado_na_forma_canonica(banco):
    repositorio = RepositorioDeVetores(banco, CifradorDeVetor(CHAVE))

    repositorio.gravar(ALUNO.upper().replace("-", ""), vetores(3))

    assert {linha[0] for linha in linhas(banco)} == {ALUNO}
    assert repositorio.tem(ALUNO)


def test_falha_no_4o_vetor_nao_deixa_nenhum_no_banco(banco):
    repositorio = RepositorioDeVetores(banco, CifradorQueFalhaNo(CHAVE, falhar_em=4))

    with pytest.raises(OSError):
        repositorio.gravar(ALUNO, vetores(5))

    assert linhas(banco) == []


def test_ja_cadastrado_sem_substituir_e_recusado(banco):
    repositorio = RepositorioDeVetores(banco, CifradorDeVetor(CHAVE))
    repositorio.gravar(ALUNO, vetores(3))

    with pytest.raises(BiometriaJaCadastrada):
        repositorio.gravar(ALUNO, vetores(5))

    assert len(linhas(banco)) == 3


def test_substituir_troca_os_antigos_pelos_novos(banco):
    repositorio = RepositorioDeVetores(banco, CifradorDeVetor(CHAVE))
    repositorio.gravar(ALUNO, vetores(3, semente=1))
    novos = vetores(4, semente=2)

    repositorio.gravar(ALUNO, novos, substituir=True)

    assert [v.tobytes() for _, v in repositorio.carregar()] == [v.tobytes() for v in novos]


def test_substituir_que_falha_mantem_os_antigos(banco):
    RepositorioDeVetores(banco, CifradorDeVetor(CHAVE)).gravar(ALUNO, vetores(3))

    with pytest.raises(OSError):
        RepositorioDeVetores(banco, CifradorQueFalhaNo(CHAVE, falhar_em=2)).gravar(ALUNO, vetores(5), substituir=True)

    assert len(linhas(banco)) == 3


def test_apagar_remove_so_o_aluno_e_e_idempotente(banco):
    outro = str(uuid.uuid4())
    repositorio = RepositorioDeVetores(banco, CifradorDeVetor(CHAVE))
    repositorio.gravar(ALUNO, vetores(3))
    repositorio.gravar(outro, vetores(3))

    assert repositorio.apagar(ALUNO) == 3
    assert repositorio.apagar(ALUNO) == 0
    assert {aluno for aluno, _ in repositorio.carregar()} == {outro}


def test_vetor_que_nao_decifra_impede_a_carga_e_diz_quantos(banco):
    RepositorioDeVetores(banco, CifradorDeVetor(CHAVE)).gravar(ALUNO, vetores(3))

    with pytest.raises(VetoresIlegiveis, match="3 vetor"):
        RepositorioDeVetores(banco, CifradorDeVetor(os.urandom(32))).carregar()


def test_vetor_com_tamanho_errado_e_recusado(banco):
    repositorio = RepositorioDeVetores(banco, CifradorDeVetor(CHAVE))

    with pytest.raises(ValueError, match="128"):
        repositorio.gravar(ALUNO, [np.zeros(64, dtype=np.float32)])


def test_apelido_da_pessoa_de_teste(banco):
    repositorio = RepositorioDeVetores(banco, CifradorDeVetor(CHAVE))

    aluno_id = repositorio.gravar_pessoa_de_teste("diego", vetores(3))

    assert repositorio.id_do_apelido("diego") == aluno_id
    assert repositorio.id_do_apelido(" Diego ") == aluno_id
    assert repositorio.id_do_apelido("outra") is None


def test_mesmo_apelido_gravado_por_outro_cadastro_no_meio_do_caminho_desfaz_tudo(banco):
    primeiro = RepositorioDeVetores(banco, CifradorDeVetor(CHAVE))
    segundo = RepositorioDeVetores(banco, CifradorDeVetor(CHAVE))
    segundo.id_do_apelido = lambda _apelido: None  # leu antes do primeiro gravar
    primeiro.gravar_pessoa_de_teste("diego", vetores(3))

    with pytest.raises(BiometriaJaCadastrada):
        segundo.gravar_pessoa_de_teste("diego", vetores(5))

    assert len(linhas(banco)) == 3


def test_apelido_com_maiusculas_e_a_mesma_pessoa(banco):
    repositorio = RepositorioDeVetores(banco, CifradorDeVetor(CHAVE))
    repositorio.gravar_pessoa_de_teste("diego", vetores(3))

    with pytest.raises(BiometriaJaCadastrada):
        repositorio.gravar_pessoa_de_teste("Diego", vetores(3))


def test_lista_os_apelidos_por_id(banco):
    repositorio = RepositorioDeVetores(banco, CifradorDeVetor(CHAVE))
    diego = repositorio.gravar_pessoa_de_teste("diego", vetores(3))
    p01 = repositorio.gravar_pessoa_de_teste("p01", vetores(3))

    assert repositorio.apelidos() == {diego: "diego", p01: "p01"}
