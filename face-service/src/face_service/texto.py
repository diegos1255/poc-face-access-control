"""Texto com acento na imagem (o putText do OpenCV não desenha "ç" nem "í")."""

from functools import lru_cache
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

FONTES = (Path("C:/Windows/Fonts/segoeui.ttf"), Path("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"))


@lru_cache(maxsize=8)
def _fonte(altura: int) -> ImageFont.ImageFont | ImageFont.FreeTypeFont:
    for caminho in FONTES:
        if caminho.exists():
            return ImageFont.truetype(str(caminho), altura)
    return ImageFont.load_default(altura)


def escrever(imagem: np.ndarray, texto: str, posicao: tuple[int, int], cor_bgr: tuple[int, int, int], altura: int) -> None:
    """Escreve o texto direto na imagem BGR."""
    rgb = Image.fromarray(imagem[:, :, ::-1])
    ImageDraw.Draw(rgb).text(posicao, texto, font=_fonte(altura), fill=cor_bgr[::-1])
    imagem[:] = np.asarray(rgb)[:, :, ::-1]
