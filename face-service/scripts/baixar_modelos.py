"""Baixa os modelos ONNX para face-service/models, conferindo o SHA-256.

Uso: python face-service/scripts/baixar_modelos.py
"""

import sys
import urllib.error

from face_service.modelos import PASTA_MODELOS, ModeloCorrompido, baixar_todos
from face_service.vivacidade import MODELO_VIVACIDADE


def main() -> int:
    try:
        baixar_todos(PASTA_MODELOS)
    except ModeloCorrompido as erro:
        print(erro, file=sys.stderr)
        return 1
    except (urllib.error.URLError, OSError) as erro:
        print(f"não consegui baixar os modelos ({erro}); confira a internet e rode de novo", file=sys.stderr)
        return 1
    print(f"modelos prontos em {PASTA_MODELOS}")
    if not MODELO_VIVACIDADE.exists():
        # o MiniFASNet não tem ONNX oficial para baixar: é convertido uma vez a partir do PyTorch (D-3)
        print(f"falta {MODELO_VIVACIDADE.name}: rode scripts/converter_minifasnet.py (instruções no topo dele)")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
