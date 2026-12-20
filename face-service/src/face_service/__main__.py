"""Linha de comando do face-service.

    python -m face_service catraca                       abre a janela "Catraca" com a webcam (tecla q fecha)
    python -m face_service cadastrar <apelido> [--substituir]
                                                         cadastra o rosto de uma pessoa de teste (só F3 a F5)
    python -m face_service limpar-medicao                apaga o SQLite e os CSVs da medição
"""

import argparse
import logging
import sqlite3
import sys
import threading

import cv2

from face_service import qualidade
from face_service.cadastro import (
    Amostragem,
    CadastroCancelado,
    Progresso,
    QualidadeInsuficiente,
    cadastrar_pessoa_de_teste,
)
from face_service.camera import Camera, CameraIndisponivel
from face_service.catraca import AMARELO, Catraca, DecisorLocal, desenhar_rosto
from face_service.config import Config
from face_service.cripto import ChaveInvalida, CifradorDeVetor, chave_de_base64
from face_service.detector import DetectorDeRosto
from face_service.medicao import limpar_medicao
from face_service.reconhecedor import Reconhecedor, Vetorizador
from face_service.repositorio import (
    BANCO_PADRAO,
    PASTA_DADOS,
    BiometriaJaCadastrada,
    RepositorioDeVetores,
    VetoresIlegiveis,
)
from face_service.texto import escrever

JANELA_CATRACA = "Catraca"
JANELA_CADASTRO = "Cadastro"
TECLA_SAIR = ord("q")
VERMELHO = (40, 40, 230)
VERDE = (60, 200, 60)
ALTURA_FAIXA = 90


def abrir_catraca(config: Config) -> int:
    try:
        repositorio = RepositorioDeVetores(BANCO_PADRAO, CifradorDeVetor(chave_de_base64(config.biometria_chave)))
        try:
            vetores, apelidos = repositorio.carregar(), repositorio.apelidos()
        finally:
            repositorio.fechar()
        reconhecedor = Reconhecedor(limiar=config.limiar_semelhanca)
        reconhecedor.carregar(vetores)
        decisor = DecisorLocal(Vetorizador(), reconhecedor, apelidos)
        detector = DetectorDeRosto()
    except (ChaveInvalida, VetoresIlegiveis, FileNotFoundError, sqlite3.Error) as erro:
        print(erro, file=sys.stderr)
        return 1
    print(f"{len(apelidos)} pessoa(s), {reconhecedor.quantidade} vetor(es), limiar {config.limiar_semelhanca}.")
    camera = Camera(indice=config.camera_indice)
    catraca = Catraca(camera, detector, decisor=decisor)
    cv2.namedWindow(JANELA_CATRACA, cv2.WINDOW_AUTOSIZE)
    camera.iniciar()
    try:
        while True:
            tela = catraca.passo()
            cv2.imshow(JANELA_CATRACA, tela.imagem)
            # com aviso na tela não há quadro novo: espera mais e não gira a CPU
            tecla = cv2.waitKey(100 if tela.mensagem else 1) & 0xFF
            if tecla == TECLA_SAIR or _janela_fechada(JANELA_CATRACA):
                return 0
    finally:
        camera.fechar()
        cv2.destroyAllWindows()


def cadastrar(config: Config, apelido: str, substituir: bool) -> int:
    apelido = apelido.strip()
    if not apelido:
        print("Informe um apelido, por exemplo: cadastrar diego", file=sys.stderr)
        return 1
    try:
        cifrador = CifradorDeVetor(chave_de_base64(config.biometria_chave))
    except ChaveInvalida as erro:
        print(erro, file=sys.stderr)
        return 1

    try:
        detector, vetorizador = DetectorDeRosto(), Vetorizador()
        repositorio = RepositorioDeVetores(BANCO_PADRAO, cifrador)
    except (FileNotFoundError, sqlite3.Error) as erro:
        print(erro, file=sys.stderr)
        return 1
    camera = Camera(indice=config.camera_indice)
    cancelar = threading.Event()
    amostragem = Amostragem(
        camera,
        detector,
        qualidade.avaliar,
        vetorizador,
        cancelar=cancelar,
        ao_ver=lambda progresso: _mostrar_progresso(progresso, cancelar),
    )
    cv2.namedWindow(JANELA_CADASTRO, cv2.WINDOW_AUTOSIZE)
    camera.iniciar()
    try:
        _, quantidade = cadastrar_pessoa_de_teste(apelido, amostragem, repositorio, substituir=substituir)
    except (CadastroCancelado, KeyboardInterrupt):
        print("Cadastro cancelado. Nada foi gravado.", file=sys.stderr)
        return 1
    except sqlite3.Error as erro:
        print(f"Erro no banco, nada foi gravado: {type(erro).__name__}", file=sys.stderr)
        return 1
    except BiometriaJaCadastrada:
        print(f"{apelido} já tem rosto cadastrado. Para trocar, use --substituir.", file=sys.stderr)
        return 1
    except QualidadeInsuficiente as erro:
        print(f"Cadastro recusado: {', '.join(erro.motivos)}. Nada foi gravado.", file=sys.stderr)
        return 1
    except CameraIndisponivel:
        print("Câmera indisponível. Nada foi gravado.", file=sys.stderr)
        return 1
    finally:
        camera.fechar()
        repositorio.fechar()
        cv2.destroyAllWindows()
    print(f"Rosto de {apelido} cadastrado: {quantidade} amostras, cifradas em {BANCO_PADRAO.name}.")
    return 0


def limpar() -> int:
    try:
        apagados = limpar_medicao(PASTA_DADOS)
    except PermissionError:
        print("Um arquivo da medição está em uso: feche a catraca ou o cadastro e rode de novo.", file=sys.stderr)
        return 1
    for arquivo in apagados:
        print(f"apagado: {arquivo.name}")
    print(f"{len(apagados)} arquivo(s) da medição apagado(s).")
    return 0


def _mostrar_progresso(progresso: Progresso, cancelar: threading.Event) -> None:
    imagem = progresso.quadro.copy()
    if progresso.rosto is not None:
        desenhar_rosto(imagem, progresso.rosto)
    faixa = imagem[:ALTURA_FAIXA]  # o Pillow só converte a faixa do texto, não o quadro inteiro
    faixa[:] = faixa // 3
    escrever(faixa, f"Amostras {progresso.aprovadas} de {progresso.alvo}", (16, 6), AMARELO, 32)
    if progresso.qualidade.ok:
        escrever(faixa, "ok, fique parado", (16, 46), VERDE, 28)
    else:
        escrever(faixa, ", ".join(progresso.qualidade.motivos), (16, 46), VERMELHO, 28)
    cv2.imshow(JANELA_CADASTRO, imagem)
    if (cv2.waitKey(1) & 0xFF) == TECLA_SAIR or _janela_fechada(JANELA_CADASTRO):
        cancelar.set()


def _janela_fechada(janela: str) -> bool:
    return cv2.getWindowProperty(janela, cv2.WND_PROP_VISIBLE) < 1


def main(argv: list[str] | None = None) -> int:
    for saida in (sys.stdout, sys.stderr):
        if hasattr(saida, "reconfigure"):
            saida.reconfigure(encoding="utf-8")  # acentos certos no Git Bash e no PowerShell
    parser = argparse.ArgumentParser(prog="python -m face_service", description="face-service da POC de catraca")
    comandos = parser.add_subparsers(dest="comando", required=True)
    comandos.add_parser("catraca", help='abre a janela "Catraca" com a webcam')
    cadastro = comandos.add_parser("cadastrar", help="cadastra o rosto de uma pessoa de teste")
    cadastro.add_argument("apelido")
    cadastro.add_argument("--substituir", action="store_true", help="troca o rosto já cadastrado")
    comandos.add_parser("limpar-medicao", help="apaga o SQLite e os CSVs da medição")
    args = parser.parse_args(argv)
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s %(message)s")
    try:
        config = Config.carregar()
    except ValueError as erro:
        print(erro, file=sys.stderr)
        return 1
    if args.comando == "catraca":
        return abrir_catraca(config)
    if args.comando == "cadastrar":
        return cadastrar(config, args.apelido, args.substituir)
    if args.comando == "limpar-medicao":
        return limpar()
    return 2


if __name__ == "__main__":
    sys.exit(main())
