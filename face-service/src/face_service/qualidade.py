"""Qualidade da amostra do cadastro (CMP-03). Valores iniciais da spec; os finais vão no resumo da F3."""

import math
from dataclasses import dataclass

import cv2
import numpy as np

from face_service.detector import Rosto

ALTURA_MINIMA = 120
NITIDEZ_MINIMA = 80.0
BRILHO_MINIMO = 60.0
BRILHO_MAXIMO = 200.0
DESVIO_NARIZ_MAXIMO = 0.20  # fração da distância entre os olhos

ROSTO_PEQUENO = "rosto pequeno"
IMAGEM_TREMIDA = "imagem tremida"
POUCA_LUZ = "pouca luz"
LUZ_DEMAIS = "luz demais"
OLHE_PARA_A_CAMERA = "olhe para a câmera"


@dataclass(frozen=True)
class Medidas:
    altura: float
    nitidez: float  # variância do Laplaciano no recorte cinza
    brilho: float  # média do recorte cinza
    desvio_nariz: float


@dataclass(frozen=True)
class Qualidade:
    ok: bool
    motivos: tuple[str, ...]


def medir(quadro: np.ndarray, rosto: Rosto) -> Medidas:
    recorte = _recorte(quadro, rosto)
    if recorte.size == 0:  # caixa toda fora do quadro
        return Medidas(altura=rosto.caixa[3], nitidez=0.0, brilho=0.0, desvio_nariz=_desvio_nariz(rosto))
    cinza = cv2.cvtColor(recorte, cv2.COLOR_BGR2GRAY)
    return Medidas(
        altura=rosto.caixa[3],
        nitidez=float(cv2.Laplacian(cinza, cv2.CV_64F).var()),
        brilho=float(cinza.mean()),
        desvio_nariz=_desvio_nariz(rosto),
    )


def avaliar_medidas(medidas: Medidas) -> Qualidade:
    motivos = []
    if medidas.altura < ALTURA_MINIMA:
        motivos.append(ROSTO_PEQUENO)
    if medidas.nitidez < NITIDEZ_MINIMA:
        motivos.append(IMAGEM_TREMIDA)
    if medidas.brilho < BRILHO_MINIMO:
        motivos.append(POUCA_LUZ)
    elif medidas.brilho > BRILHO_MAXIMO:
        motivos.append(LUZ_DEMAIS)
    if medidas.desvio_nariz > DESVIO_NARIZ_MAXIMO:
        motivos.append(OLHE_PARA_A_CAMERA)
    return Qualidade(ok=not motivos, motivos=tuple(motivos))


def avaliar(quadro: np.ndarray, rosto: Rosto) -> Qualidade:
    return avaliar_medidas(medir(quadro, rosto))


def _recorte(quadro: np.ndarray, rosto: Rosto) -> np.ndarray:
    altura, largura = quadro.shape[:2]
    x, y, w, h = rosto.caixa
    x0, y0 = max(0, int(x)), max(0, int(y))
    x1, y1 = min(largura, int(x + w)), min(altura, int(y + h))
    return quadro[y0:y1, x0:x1]


def _desvio_nariz(rosto: Rosto) -> float:
    (olho_d_x, olho_d_y), (olho_e_x, olho_e_y), (nariz_x, _) = rosto.pontos[:3]
    distancia_olhos = math.hypot(olho_e_x - olho_d_x, olho_e_y - olho_d_y)
    if distancia_olhos == 0:
        return math.inf
    meio_x = (olho_d_x + olho_e_x) / 2
    return abs(nariz_x - meio_x) / distancia_olhos
