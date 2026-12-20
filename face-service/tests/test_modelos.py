import hashlib
from pathlib import Path

import pytest

from face_service.modelos import MODELOS, Modelo, ModeloCorrompido, baixar_todos

CONTEUDO = b"modelo de teste"
HASH_CERTO = hashlib.sha256(CONTEUDO).hexdigest()


class BaixadorFalso:
    def __init__(self, conteudo: bytes):
        self.conteudo = conteudo
        self.chamadas = 0

    def __call__(self, url: str, destino: Path) -> None:
        self.chamadas += 1
        destino.write_bytes(self.conteudo)


def modelo_de_teste(sha256: str = HASH_CERTO) -> Modelo:
    return Modelo(nome="teste.onnx", url="https://exemplo/teste.onnx", sha256=sha256)


def test_baixa_e_confere_o_hash(tmp_path):
    baixador = BaixadorFalso(CONTEUDO)

    baixar_todos(tmp_path, [modelo_de_teste()], baixador)

    assert (tmp_path / "teste.onnx").read_bytes() == CONTEUDO


def test_hash_errado_apaga_o_arquivo_e_falha(tmp_path):
    baixador = BaixadorFalso(b"conteudo adulterado")

    with pytest.raises(ModeloCorrompido, match="modelo corrompido: teste.onnx"):
        baixar_todos(tmp_path, [modelo_de_teste()], baixador)

    assert not (tmp_path / "teste.onnx").exists()


def test_nao_baixa_de_novo_quando_o_arquivo_ja_esta_certo(tmp_path):
    (tmp_path / "teste.onnx").write_bytes(CONTEUDO)
    baixador = BaixadorFalso(CONTEUDO)

    baixar_todos(tmp_path, [modelo_de_teste()], baixador)

    assert baixador.chamadas == 0


def test_baixa_de_novo_quando_o_arquivo_existente_esta_errado(tmp_path):
    (tmp_path / "teste.onnx").write_bytes(b"pela metade")
    baixador = BaixadorFalso(CONTEUDO)

    baixar_todos(tmp_path, [modelo_de_teste()], baixador)

    assert baixador.chamadas == 1
    assert (tmp_path / "teste.onnx").read_bytes() == CONTEUDO


def test_lista_tem_yunet_e_sface_com_hash_fixado():
    nomes = {m.nome: m.sha256 for m in MODELOS}
    assert nomes["face_detection_yunet_2023mar.onnx"] == "8f2383e4dd3cfbb4553ea8718107fc0423210dc964f9f4280604804ed2552fa4"
    assert nomes["face_recognition_sface_2021dec.onnx"] == "0ba9fbfa01b5270c96627c4ef784da859931e02f04419c829e83484087c34e79"
