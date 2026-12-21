"""Vivacidade com o MiniFASNetV2 (CMP-04): pessoa real ou foto, tela e vídeo.

O pré-processamento segue o projeto original (Silent-Face-Anti-Spoofing): caixa do rosto ampliada 2,7 vezes,
recorte redimensionado para 80×80, imagem BGR em float32 sem dividir por 255.
"""

import hashlib
from pathlib import Path

import cv2
import numpy as np
import onnxruntime as ort

from face_service.detector import Rosto
from face_service.modelos import PASTA_MODELOS, ModeloCorrompido

MODELO_VIVACIDADE = PASTA_MODELOS / "minifasnet_v2_2.7_80x80.onnx"
# a conversão é reproduzível (commit, pesos e opset fixos): o mesmo ONNX sai com este SHA-256
SHA256_VIVACIDADE = "d3fd0c60fb5d6b7972be1c759b5d8549894be276eeb657a281fd751e6fa59565"
ESCALA = 2.7
LADO = 80
CLASSE_REAL = 1
LIMIAR_PADRAO = 0.80
QUADROS_REAIS_PADRAO = 3
QUADROS_FALSOS_PARA_FRAUDE = 3
TOLERANCIA = 1e-6  # o limiar é inclusivo

AGUARDANDO = "AGUARDANDO"
REAL = "REAL"
FRAUDE = "FRAUDE"


def caixa_ampliada(largura: int, altura: int, caixa: tuple[float, float, float, float]) -> tuple[int, int, int, int]:
    """(x0, y0, x1, y1) inclusivos da caixa ampliada, empurrada para dentro do quadro (CropImage._get_new_box)."""
    x, y, w, h = caixa
    w, h = max(w, 1.0), max(h, 1.0)
    escala = min((altura - 1) / h, (largura - 1) / w, ESCALA)
    nova_w, nova_h = w * escala, h * escala
    centro_x, centro_y = x + w / 2, y + h / 2
    x0, y0 = centro_x - nova_w / 2, centro_y - nova_h / 2
    x1, y1 = centro_x + nova_w / 2, centro_y + nova_h / 2
    if x0 < 0:
        x1 -= x0
        x0 = 0
    if y0 < 0:
        y1 -= y0
        y0 = 0
    if x1 > largura - 1:
        x0 -= x1 - largura + 1
        x1 = largura - 1
    if y1 > altura - 1:
        y0 -= y1 - altura + 1
        y1 = altura - 1
    return int(x0), int(y0), int(x1), int(y1)


class AvaliadorDeVivacidade:
    def __init__(self, caminho_modelo: Path = MODELO_VIVACIDADE):
        if not caminho_modelo.exists():
            raise FileNotFoundError(
                f"modelo {caminho_modelo.name} ausente. Rode scripts/converter_minifasnet.py (veja o README dele)"
            )
        conteudo = caminho_modelo.read_bytes()
        if hashlib.sha256(conteudo).hexdigest() != SHA256_VIVACIDADE:
            raise ModeloCorrompido(
                f"modelo corrompido: {caminho_modelo.name}. Apague e rode scripts/converter_minifasnet.py de novo"
            )
        self._sessao = ort.InferenceSession(conteudo, providers=["CPUExecutionProvider"])
        self._entrada = self._sessao.get_inputs()[0].name

    def __call__(self, quadro: np.ndarray, rosto: Rosto) -> float:
        """Probabilidade de ser uma pessoa real, de 0 a 1."""
        altura, largura = quadro.shape[:2]
        x0, y0, x1, y1 = caixa_ampliada(largura, altura, rosto.caixa)
        x0, y0 = max(0, x0), max(0, y0)
        recorte = quadro[y0 : y1 + 1, x0 : x1 + 1]
        if recorte.size == 0:
            return 0.0
        entrada = cv2.resize(recorte, (LADO, LADO)).astype(np.float32).transpose(2, 0, 1)[np.newaxis]
        probabilidades = self._sessao.run(None, {self._entrada: entrada})[0]
        return float(probabilidades[0, CLASSE_REAL])


class SequenciaDeVivacidade:
    """Só segue para o 1:N depois de N quadros reais seguidos; 3 quadros falsos seguidos viram fraude."""

    def __init__(self, limiar: float = LIMIAR_PADRAO, quadros_reais: int = QUADROS_REAIS_PADRAO):
        self._limiar = limiar
        self._quadros_reais = quadros_reais
        self._reais = 0
        self._falsos = 0

    def registrar(self, vivacidade: float) -> str:
        if vivacidade >= self._limiar - TOLERANCIA:
            self._reais, self._falsos = self._reais + 1, 0
            if self._reais >= self._quadros_reais:
                self.reiniciar()
                return REAL
        else:
            self._reais, self._falsos = 0, self._falsos + 1
            if self._falsos >= QUADROS_FALSOS_PARA_FRAUDE:
                self.reiniciar()
                return FRAUDE
        return AGUARDANDO

    def reiniciar(self) -> None:
        self._reais = self._falsos = 0
