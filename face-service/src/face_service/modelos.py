"""Download dos modelos ONNX com o SHA-256 conferido."""

import hashlib
import urllib.request
from collections.abc import Callable, Iterable
from dataclasses import dataclass
from pathlib import Path

PASTA_MODELOS = Path(__file__).resolve().parents[2] / "models"


@dataclass(frozen=True)
class Modelo:
    nome: str
    url: str
    sha256: str


class ModeloCorrompido(Exception):
    pass


ZOO = "https://github.com/opencv/opencv_zoo/raw/main/models"

MODELOS = [
    Modelo(
        nome="face_detection_yunet_2023mar.onnx",
        url=f"{ZOO}/face_detection_yunet/face_detection_yunet_2023mar.onnx",
        sha256="8f2383e4dd3cfbb4553ea8718107fc0423210dc964f9f4280604804ed2552fa4",
    ),
    Modelo(
        nome="face_recognition_sface_2021dec.onnx",
        url=f"{ZOO}/face_recognition_sface/face_recognition_sface_2021dec.onnx",
        sha256="0ba9fbfa01b5270c96627c4ef784da859931e02f04419c829e83484087c34e79",
    ),
]

Baixador = Callable[[str, Path], None]


def baixar_por_http(url: str, destino: Path) -> None:
    urllib.request.urlretrieve(url, destino)


def sha256_do_arquivo(caminho: Path) -> str:
    resumo = hashlib.sha256()
    with caminho.open("rb") as arquivo:
        for bloco in iter(lambda: arquivo.read(1 << 20), b""):
            resumo.update(bloco)
    return resumo.hexdigest()


def baixar_todos(pasta: Path, modelos: Iterable[Modelo] = MODELOS, baixador: Baixador = baixar_por_http) -> None:
    pasta.mkdir(parents=True, exist_ok=True)
    for modelo in modelos:
        destino = pasta / modelo.nome
        if destino.exists() and sha256_do_arquivo(destino) == modelo.sha256:
            continue
        baixador(modelo.url, destino)
        if sha256_do_arquivo(destino) != modelo.sha256:
            destino.unlink()
            raise ModeloCorrompido(f"modelo corrompido: {modelo.nome}")
