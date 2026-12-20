"""Cifra dos vetores do rosto com AES-256-GCM (CMP-06)."""

import base64
import binascii
import os
import uuid

from cryptography.hazmat.primitives.ciphers.aead import AESGCM

TAMANHO_CHAVE = 32
TAMANHO_NONCE = 12
MSG_CHAVE_INVALIDA = "BIOMETRIA_CHAVE precisa ter 32 bytes (em base64; gere com scripts/gerar_env.py)"


class ChaveInvalida(ValueError):
    pass


def chave_de_base64(valor: str | None) -> bytes:
    try:
        chave = base64.b64decode(valor or "", validate=True)
    except (binascii.Error, ValueError):
        raise ChaveInvalida(MSG_CHAVE_INVALIDA) from None
    if len(chave) != TAMANHO_CHAVE:
        raise ChaveInvalida(MSG_CHAVE_INVALIDA)
    return chave


def id_canonico(valor: str) -> str:
    """UUID em minúsculas com hífen; é o dado associado da cifra."""
    return str(uuid.UUID(str(valor)))


class CifradorDeVetor:
    def __init__(self, chave: bytes):
        if len(chave) != TAMANHO_CHAVE:
            raise ChaveInvalida(MSG_CHAVE_INVALIDA)
        self._aes = AESGCM(chave)

    def cifrar(self, dado: bytes, dado_associado: str) -> tuple[bytes, bytes]:
        """Devolve (nonce, cifrado + tag). Nonce novo a cada chamada."""
        nonce = os.urandom(TAMANHO_NONCE)
        return nonce, self._aes.encrypt(nonce, dado, dado_associado.encode())

    def decifrar(self, nonce: bytes, cifrado: bytes, dado_associado: str) -> bytes:
        return self._aes.decrypt(nonce, cifrado, dado_associado.encode())
