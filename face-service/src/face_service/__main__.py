"""Linha de comando do face-service.

    python -m face_service catraca    abre a janela "Catraca" com a webcam (tecla q fecha)
"""

import argparse
import sys

import cv2

from face_service.camera import Camera
from face_service.catraca import Catraca
from face_service.config import Config
from face_service.detector import DetectorDeRosto

JANELA = "Catraca"
TECLA_SAIR = ord("q")


def abrir_catraca(config: Config) -> int:
    camera = Camera(indice=config.camera_indice)
    catraca = Catraca(camera, DetectorDeRosto())
    cv2.namedWindow(JANELA, cv2.WINDOW_AUTOSIZE)
    camera.iniciar()
    try:
        while True:
            tela = catraca.passo()
            cv2.imshow(JANELA, tela.imagem)
            # com aviso na tela não há quadro novo: espera mais e não gira a CPU
            tecla = cv2.waitKey(100 if tela.mensagem else 1) & 0xFF
            fechou_no_x = cv2.getWindowProperty(JANELA, cv2.WND_PROP_VISIBLE) < 1
            if tecla == TECLA_SAIR or fechou_no_x:
                return 0
    finally:
        camera.fechar()
        cv2.destroyAllWindows()


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(prog="python -m face_service", description="face-service da POC de catraca")
    comandos = parser.add_subparsers(dest="comando", required=True)
    comandos.add_parser("catraca", help='abre a janela "Catraca" com a webcam')
    args = parser.parse_args(argv)
    config = Config.carregar()
    if args.comando == "catraca":
        return abrir_catraca(config)
    return 2


if __name__ == "__main__":
    sys.exit(main())
