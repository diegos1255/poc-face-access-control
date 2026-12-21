"""Cadastro do rosto: amostragem com qualidade e gravação cifrada (CMP-03, REQ-03).

As amostras ficam só em memória (PJ-01): só os vetores cifrados vão para o banco.
"""

import threading
import time
from collections import Counter
from collections.abc import Callable
from dataclasses import dataclass
from typing import Protocol

import numpy as np

from face_service.camera import AbrindoCamera
from face_service.detector import Rosto
from face_service.qualidade import Qualidade
from face_service.repositorio import BiometriaJaCadastrada, RepositorioDeVetores

ALVO_AMOSTRAS = 5
MINIMO_AMOSTRAS = 3
INTERVALO_ENTRE_AMOSTRAS_SEGUNDOS = 0.3
ORCAMENTO_SEGUNDOS = 20.0
NENHUM_ROSTO = "nenhum rosto"
CAMERA_SEM_IMAGEM = "câmera sem imagem"


class QualidadeInsuficiente(Exception):
    def __init__(self, motivos: tuple[str, ...]):
        super().__init__("qualidade insuficiente: " + ", ".join(motivos))
        self.motivos = motivos


class CadastroCancelado(Exception):
    pass


class FonteDeQuadros(Protocol):
    def ler(self) -> np.ndarray: ...


class Detector(Protocol):
    def detectar_maior(self, quadro: np.ndarray) -> Rosto | None: ...


@dataclass(frozen=True)
class Progresso:
    quadro: np.ndarray
    rosto: Rosto | None
    qualidade: Qualidade
    aprovadas: int
    alvo: int = ALVO_AMOSTRAS


class PainelDoCadastro:
    """Cadastro pela API em andamento e o último progresso, para a janela da catraca mostrar e não decidir."""

    def __init__(self):
        self._trava = threading.Lock()
        self._ativo = False
        self._progresso: Progresso | None = None

    def comecar(self) -> None:
        with self._trava:
            self._ativo, self._progresso = True, None

    def atualizar(self, progresso: Progresso) -> None:
        with self._trava:
            if self._ativo:
                self._progresso = progresso

    def terminar(self) -> None:
        with self._trava:
            self._ativo, self._progresso = False, None

    def situacao(self) -> tuple[bool, Progresso | None]:
        with self._trava:
            return self._ativo, self._progresso


class Amostragem:
    def __init__(
        self,
        camera: FonteDeQuadros,
        detector: Detector,
        avaliar: Callable[[np.ndarray, Rosto], Qualidade],
        vetorizar: Callable[[np.ndarray, Rosto], np.ndarray],
        relogio: Callable[[], float] = time.monotonic,
        cancelar: threading.Event | None = None,
        ao_ver: Callable[[Progresso], None] | None = None,
    ):
        self._camera = camera
        self._detector = detector
        self._avaliar = avaliar
        self._vetorizar = vetorizar
        self._relogio = relogio
        self._cancelar = cancelar or threading.Event()
        self._ao_ver = ao_ver or (lambda _progresso: None)

    def executar(self) -> list[np.ndarray]:
        """Junta de 3 a 5 vetores em até 20 s; com menos de 3, QualidadeInsuficiente."""
        inicio = self._relogio()
        ultima_amostra = -float("inf")
        vetores: list[np.ndarray] = []
        recusas: Counter[str] = Counter()
        while len(vetores) < ALVO_AMOSTRAS and self._relogio() - inicio < ORCAMENTO_SEGUNDOS:
            self._conferir_cancelamento()
            try:
                quadro = self._camera.ler()
            except AbrindoCamera:
                continue
            agora = self._relogio()
            rosto = self._detector.detectar_maior(quadro)
            qualidade = self._avaliar(quadro, rosto) if rosto else Qualidade(ok=False, motivos=(NENHUM_ROSTO,))
            if not qualidade.ok:
                recusas.update(qualidade.motivos)
            elif agora - ultima_amostra >= INTERVALO_ENTRE_AMOSTRAS_SEGUNDOS:
                vetores.append(self._vetorizar(quadro, rosto))
                ultima_amostra = agora
            self._ao_ver(Progresso(quadro, rosto, qualidade, len(vetores)))
        self._conferir_cancelamento()
        if len(vetores) < MINIMO_AMOSTRAS:
            motivos = tuple(motivo for motivo, _ in recusas.most_common(2)) or (CAMERA_SEM_IMAGEM,)
            raise QualidadeInsuficiente(motivos)
        return vetores

    def _conferir_cancelamento(self) -> None:
        if self._cancelar.is_set():
            raise CadastroCancelado()


def cadastrar_pessoa_de_teste(
    apelido: str, amostragem: Amostragem, repositorio: RepositorioDeVetores, substituir: bool = False
) -> tuple[str, int]:
    """Comando `cadastrar <apelido>` (teste e medição). Devolve o id e quantos vetores gravou."""
    existente = repositorio.id_do_apelido(apelido)  # confere antes de abrir a câmera
    if existente and repositorio.tem(existente) and not substituir:
        raise BiometriaJaCadastrada(existente)
    vetores = amostragem.executar()
    aluno_id = repositorio.gravar_pessoa_de_teste(apelido, vetores, substituir=substituir)
    return aluno_id, len(vetores)
