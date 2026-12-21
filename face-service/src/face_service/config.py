"""Configuração do face-service, lida do .env da raiz do repositório e do ambiente."""

import os
from collections.abc import Mapping
from dataclasses import dataclass
from pathlib import Path

from dotenv import find_dotenv, load_dotenv

ENV_DA_RAIZ = Path(__file__).resolve().parents[3] / ".env"


def _inteiro(ambiente: Mapping[str, str], nome: str, padrao: int) -> int:
    valor = ambiente.get(nome)
    if valor is None or valor == "":
        return padrao
    try:
        return int(valor)
    except ValueError:
        raise ValueError(f"{nome} precisa ser um número inteiro (veio {valor!r})") from None


def _inteiro_positivo(ambiente: Mapping[str, str], nome: str, padrao: int) -> int:
    valor = _inteiro(ambiente, nome, padrao)
    if valor < 1:
        raise ValueError(f"{nome} precisa ser pelo menos 1 (veio {valor})")
    return valor


def _fracao(ambiente: Mapping[str, str], nome: str, padrao: float) -> float:
    valor = ambiente.get(nome)
    if valor is None or valor == "":
        return padrao
    try:
        numero = float(valor)
    except ValueError:
        numero = -1.0
    if not 0.0 <= numero <= 1.0:
        raise ValueError(f"{nome} precisa ser um número de 0 a 1, com ponto (veio {valor!r})")
    return numero


BANCOS = ("sqlite", "postgres")


def _banco(ambiente: Mapping[str, str]) -> str:
    valor = (ambiente.get("BIOMETRIA_BANCO") or "postgres").strip().lower()
    if valor not in BANCOS:
        raise ValueError(f"BIOMETRIA_BANCO precisa ser sqlite ou postgres (veio {valor!r})")
    return valor


@dataclass(frozen=True)
class Config:
    camera_indice: int
    biometria_chave: str | None = None  # validada por cripto.chave_de_base64 no comando que precisa dela
    limiar_semelhanca: float = 0.363
    limiar_vivacidade: float = 0.80
    quadros_reais: int = 3
    service_token: str | None = None  # cabeçalho X-Service-Token da API (F6)
    biometria_banco: str = "postgres"  # sqlite só para as pessoas de teste e a medição (F3 a F5, D-8)
    biometria_db_url: str = "postgresql://biometria_app@127.0.0.1:5450/academia"
    biometria_db_password: str | None = None
    access_api_url: str = "http://127.0.0.1:8180"

    @classmethod
    def de_ambiente(cls, ambiente: Mapping[str, str]) -> "Config":
        return cls(
            camera_indice=_inteiro(ambiente, "CAMERA_INDICE", 0),
            biometria_chave=ambiente.get("BIOMETRIA_CHAVE"),
            limiar_semelhanca=_fracao(ambiente, "LIMIAR_SEMELHANCA", 0.363),
            limiar_vivacidade=_fracao(ambiente, "LIMIAR_VIVACIDADE", 0.80),
            quadros_reais=_inteiro_positivo(ambiente, "QUADROS_REAIS", 3),
            service_token=ambiente.get("SERVICE_TOKEN"),
            biometria_banco=_banco(ambiente),
            biometria_db_url=ambiente.get("BIOMETRIA_DB_URL") or cls.biometria_db_url,
            biometria_db_password=ambiente.get("BIOMETRIA_DB_PASSWORD"),
            access_api_url=ambiente.get("ACCESS_API_URL") or cls.access_api_url,
        )

    @classmethod
    def carregar(cls) -> "Config":
        # instalação editável: o .env da raiz do repositório; senão, o primeiro .env a partir da pasta atual
        load_dotenv(ENV_DA_RAIZ if ENV_DA_RAIZ.exists() else find_dotenv(usecwd=True))
        return cls.de_ambiente(os.environ)
