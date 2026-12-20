"""Cria o .env da raiz a partir do .env.example, com chaves e senhas aleatórias.

Uso: python scripts/gerar_env.py [--forcar]
Sem --forcar, recusa se o .env já existe: trocar as chaves torna ilegíveis os dados já gravados.
"""

import argparse
import base64
import secrets
import sys
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent

CHAVES_32_BYTES = ("BIOMETRIA_CHAVE", "ACADEMIA_CHAVE_DADOS", "ACADEMIA_CHAVE_HMAC", "JWT_SEGREDO")
SENHAS = ("SERVICE_TOKEN", "POSTGRES_PASSWORD", "ACADEMIA_DB_PASSWORD", "BIOMETRIA_DB_PASSWORD")
SEGREDOS = CHAVES_32_BYTES + SENHAS


def novo_valor(nome: str) -> str:
    if nome in CHAVES_32_BYTES:
        return base64.b64encode(secrets.token_bytes(32)).decode()
    return secrets.token_urlsafe(32)


def preencher(exemplo: str) -> str:
    linhas = []
    for linha in exemplo.splitlines():
        nome = linha.split("=", 1)[0].strip()
        if not linha.startswith("#") and "=" in linha and nome in SEGREDOS:
            linha = f"{nome}={novo_valor(nome)}"
        linhas.append(linha)
    return "\n".join(linhas) + "\n"


def gerar(destino: Path, exemplo: Path, forcar: bool) -> int:
    if destino.exists() and not forcar:
        print(
            "o .env já existe; use --forcar para trocar todas as chaves, "
            "o que torna ilegíveis os dados já gravados",
            file=sys.stderr,
        )
        return 1
    destino.write_text(preencher(exemplo.read_text(encoding="utf-8")), encoding="utf-8")
    print(f".env criado em {destino}")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--forcar", action="store_true", help="sobrescreve o .env existente")
    args = parser.parse_args()
    return gerar(RAIZ / ".env", RAIZ / ".env.example", args.forcar)


if __name__ == "__main__":
    sys.exit(main())
