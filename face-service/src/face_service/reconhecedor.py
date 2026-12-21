"""Vetor do rosto com o SFace e reconhecimento 1:N (CMP-05)."""

import logging
from collections.abc import Sequence
from dataclasses import dataclass
from pathlib import Path

import cv2
import numpy as np

from face_service.detector import Rosto
from face_service.modelos import PASTA_MODELOS

MODELO_SFACE = PASTA_MODELOS / "face_recognition_sface_2021dec.onnx"
LIMIAR_PADRAO = 0.363  # o do OpenCV para o SFace; o escolhido na medição vai no .env (LIMIAR_SEMELHANCA)
# folga para o float32: 0,363 calculado pode sair 0,36299998 e o limiar é inclusivo
TOLERANCIA = 1e-6

log = logging.getLogger(__name__)


class Vetorizador:
    def __init__(self, caminho_modelo: Path = MODELO_SFACE):
        if not caminho_modelo.exists():
            raise FileNotFoundError(f"modelo {caminho_modelo.name} ausente. Rode scripts/baixar_modelos.py")
        self._sface = cv2.FaceRecognizerSF.create(str(caminho_modelo), "")

    def __call__(self, quadro: np.ndarray, rosto: Rosto) -> np.ndarray:
        """Alinha pelos 5 pontos e devolve o vetor de 128 float32 com norma 1."""
        linha_yunet = np.array([*rosto.caixa, *(v for ponto in rosto.pontos for v in ponto), rosto.confianca],
                               dtype=np.float32)
        alinhado = self._sface.alignCrop(quadro, linha_yunet)
        vetor = self._sface.feature(alinhado).reshape(-1).astype(np.float32)
        return vetor / np.linalg.norm(vetor)


def _valido(vetor: np.ndarray) -> bool:
    return bool(np.all(np.isfinite(vetor))) and float(np.linalg.norm(vetor)) > 0


@dataclass(frozen=True)
class Identificacao:
    aluno_id: str | None  # None = desconhecido
    semelhanca: float  # cosseno do melhor vetor; 0 sem vetores


class Reconhecedor:
    """Compara o vetor de entrada com todos os vetores em memória e fica com o mais parecido."""

    def __init__(self, limiar: float = LIMIAR_PADRAO):
        self._limiar = limiar
        # ids e matriz trocados juntos, numa atribuição só: a janela da catraca lê enquanto a API recarrega
        self._dados: tuple[list[str], np.ndarray] = ([], np.zeros((0, 128), dtype=np.float32))

    def carregar(self, vetores: Sequence[tuple[str, np.ndarray]]) -> None:
        """Carrega e normaliza; vetor zerado ou com NaN é descartado (viraria NaN e negaria todo mundo)."""
        validos = [(aluno_id, v.astype(np.float32)) for aluno_id, v in vetores if _valido(v)]
        if len(validos) < len(vetores):
            log.warning("%d vetor(es) inválido(s) descartado(s) na carga", len(vetores) - len(validos))
        if not validos:
            self._dados = ([], np.zeros((0, 128), dtype=np.float32))
            return
        matriz = np.stack([vetor for _, vetor in validos])
        self._dados = ([aluno_id for aluno_id, _ in validos], matriz / np.linalg.norm(matriz, axis=1, keepdims=True))

    def identificar(self, vetor: np.ndarray) -> Identificacao:
        ids, matriz = self._dados
        if not ids:
            return Identificacao(None, 0.0)
        semelhancas = matriz @ vetor.astype(np.float32)
        melhor = int(np.argmax(semelhancas))
        semelhanca = float(semelhancas[melhor])
        aluno_id = ids[melhor] if semelhanca >= self._limiar - TOLERANCIA else None
        return Identificacao(aluno_id, semelhanca)

    def rosto_de_outro(self, amostras: Sequence[np.ndarray], aluno_id: str) -> Identificacao | None:
        """REQ-16: a maior semelhança de qualquer amostra com qualquer vetor de OUTRO id, se chegar ao limiar."""
        ids, matriz = self._dados
        outros = [i for i, dono in enumerate(ids) if dono != aluno_id]
        if not outros or not amostras:
            return None
        semelhancas = matriz[outros] @ np.stack([a.astype(np.float32) for a in amostras]).T
        linha, _ = np.unravel_index(int(np.argmax(semelhancas)), semelhancas.shape)
        semelhanca = float(semelhancas.max())
        if semelhanca < self._limiar - TOLERANCIA:
            return None
        return Identificacao(ids[outros[int(linha)]], semelhanca)

    @property
    def quantidade(self) -> int:
        return len(self._dados[0])
