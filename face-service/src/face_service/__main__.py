"""Linha de comando do face-service.

    python -m face_service catraca                       abre a janela "Catraca" com a webcam (tecla q fecha)
    python -m face_service cadastrar <apelido> [--substituir]
                                                         cadastra o rosto de uma pessoa de teste (só F3 a F5)
    python -m face_service limpar-medicao                apaga o SQLite e os CSVs da medição
    python -m face_service api                           sobe a API em 127.0.0.1:8100 com a janela da catraca junto
"""

import argparse
import logging
import sqlite3
import sys
import threading
import time
from datetime import datetime

import cv2
import psycopg
import uvicorn

from face_service import qualidade
from face_service.access_api import ClienteAccessApi, Passagens
from face_service.api import ServicoDeRostos, criar_app
from face_service.cadastro import (
    Amostragem,
    CadastroCancelado,
    PainelDoCadastro,
    Progresso,
    QualidadeInsuficiente,
    cadastrar_pessoa_de_teste,
)
from face_service.camera import Camera, CameraIndisponivel
from face_service.catraca import Catraca, DecisorLocal, desenhar_progresso
from face_service.config import Config
from face_service.cripto import ChaveInvalida, CifradorDeVetor, chave_de_base64
from face_service.detector import DetectorDeRosto
from face_service.medicao import CSV_FRAUDE, RELATORIO_FRAUDE, limpar_medicao, registrar_limpeza
from face_service.modelos import ModeloCorrompido
from face_service.reconhecedor import Reconhecedor, Vetorizador
from face_service.repositorio import (
    BANCO_PADRAO,
    PASTA_DADOS,
    BiometriaJaCadastrada,
    RepositorioDeVetores,
    VetoresIlegiveis,
)
from face_service.repositorio_postgres import RepositorioPostgres
from face_service.vivacidade import AvaliadorDeVivacidade, SequenciaDeVivacidade

JANELA_CATRACA = "Catraca"
JANELA_CADASTRO = "Cadastro"
TECLA_SAIR = ord("q")
HOST_API = "127.0.0.1"  # R-5 / PJ-07: nunca 0.0.0.0
PORTA_API = 8100


def abrir_catraca(config: Config) -> int:
    try:
        repositorio = RepositorioDeVetores(BANCO_PADRAO, CifradorDeVetor(chave_de_base64(config.biometria_chave)))
        try:
            vetores, apelidos = repositorio.carregar(), repositorio.apelidos()
        finally:
            repositorio.fechar()
        reconhecedor = Reconhecedor(limiar=config.limiar_semelhanca)
        reconhecedor.carregar(vetores)
        camera = Camera(indice=config.camera_indice)
        catraca = _montar_catraca(config, camera, reconhecedor, apelidos)
    except (ChaveInvalida, VetoresIlegiveis, FileNotFoundError, ModeloCorrompido, sqlite3.Error) as erro:
        print(erro, file=sys.stderr)
        return 1
    _resumo(config, len(apelidos), reconhecedor.quantidade)
    camera.iniciar()
    try:
        return _rodar_janela(catraca)
    finally:
        camera.fechar()


def abrir_api(config: Config) -> int:
    """API em 127.0.0.1:8100 numa thread e a janela da catraca na principal, com a mesma câmera e matriz."""
    if not config.service_token or config.service_token == "troque":
        print("SERVICE_TOKEN ausente no .env: rode scripts/gerar_env.py ou defina um token.", file=sys.stderr)
        return 1
    if config.biometria_banco != "postgres":
        print("No modo api os vetores ficam no PostgreSQL (F9): troque para BIOMETRIA_BANCO=postgres no .env "
              "e confira BIOMETRIA_DB_PASSWORD. O SQLite fica só para catraca, cadastrar e as medições.",
              file=sys.stderr)
        return 1
    try:
        repositorio = abrir_repositorio(config)
    except (ChaveInvalida, sqlite3.Error) as erro:
        print(erro, file=sys.stderr)
        return 1
    except psycopg.Error as erro:
        print(f"PostgreSQL indisponível ({type(erro).__name__}): confira o docker compose e BIOMETRIA_DB_PASSWORD.",
              file=sys.stderr)
        return 1
    try:
        reconhecedor = Reconhecedor(limiar=config.limiar_semelhanca)
        camera = Camera(indice=config.camera_indice)
        servico = ServicoDeRostos(
            camera=camera,
            detector=DetectorDeRosto(),
            avaliar=qualidade.AvaliadorDeQualidade(AvaliadorDeVivacidade(), config.limiar_vivacidade),
            vetorizar=Vetorizador(),
            vivacidade=AvaliadorDeVivacidade(),
            repositorio=repositorio,
            reconhecedor=reconhecedor,
            limiar_vivacidade=config.limiar_vivacidade,
        )
        apelidos = repositorio.apelidos()
        # F9: a decisão vem da access-api (falha fechada, anti-repetição por evento)
        passagens = Passagens(ClienteAccessApi(config.access_api_url, config.service_token))
        catraca = _montar_catraca(config, camera, reconhecedor, apelidos, painel=servico.painel, passagens=passagens)
    except (VetoresIlegiveis, FileNotFoundError, ModeloCorrompido, sqlite3.Error, psycopg.Error) as erro:
        print(erro, file=sys.stderr)
        repositorio.fechar()
        return 1
    servidor = uvicorn.Server(
        uvicorn.Config(criar_app(servico, config.service_token), host=HOST_API, port=PORTA_API,
                       log_level="warning", access_log=False, timeout_graceful_shutdown=2)
    )
    thread = threading.Thread(target=servidor.run, name="api", daemon=True)
    thread.start()
    try:
        if not _esperar_api(servidor, thread):
            print(f"A API não subiu em {HOST_API}:{PORTA_API}: a porta está em uso?", file=sys.stderr)
            return 1
        print(f"{reconhecedor.quantidade} vetor(es) no {config.biometria_banco}, limiar {config.limiar_semelhanca}; "
              f"decisão pela access-api em {config.access_api_url}.")
        print(f"API em http://{HOST_API}:{PORTA_API} (q na janela encerra a API e a catraca).")
        camera.iniciar()
        try:
            return _rodar_janela(catraca)
        finally:
            camera.fechar()
    finally:
        servico.cancelar_todos()  # o cadastro em andamento termina com 409 e não grava nada
        servidor.should_exit = True
        thread.join(timeout=5)
        if not thread.is_alive():  # com a API ainda de pé, o processo termina e o SQLite fecha com ele
            repositorio.fechar()


def _esperar_api(servidor: uvicorn.Server, thread: threading.Thread, limite: float = 10.0) -> bool:
    fim = time.monotonic() + limite
    while time.monotonic() < fim and thread.is_alive() and not servidor.started:
        time.sleep(0.05)
    return servidor.started


def _montar_catraca(
    config: Config,
    camera: Camera,
    reconhecedor: Reconhecedor,
    apelidos: dict[str, str],
    painel: PainelDoCadastro | None = None,
    passagens: Passagens | None = None,
) -> Catraca:
    decisor = DecisorLocal(Vetorizador(), reconhecedor, apelidos)
    sequencia = SequenciaDeVivacidade(config.limiar_vivacidade, config.quadros_reais)
    return Catraca(camera, DetectorDeRosto(), decisor=decisor, vivacidade=AvaliadorDeVivacidade(),
                   sequencia=sequencia, painel=painel, passagens=passagens)


def abrir_repositorio(config: Config) -> RepositorioPostgres:
    """Modo api (F9 em diante): vetores no PostgreSQL, esquema biometria (D-8)."""
    cifrador = CifradorDeVetor(chave_de_base64(config.biometria_chave))
    return RepositorioPostgres(config.biometria_db_url, config.biometria_db_password, cifrador)


def _resumo(config: Config, pessoas: int, vetores: int) -> None:
    print(
        f"{pessoas} pessoa(s) de teste, {vetores} vetor(es), limiar {config.limiar_semelhanca}, "
        f"vivacidade {config.limiar_vivacidade} em {config.quadros_reais} quadros seguidos."
    )


def _rodar_janela(catraca: Catraca) -> int:
    cv2.namedWindow(JANELA_CATRACA, cv2.WINDOW_AUTOSIZE)
    try:
        while True:
            tela = catraca.passo()
            cv2.imshow(JANELA_CATRACA, tela.imagem)
            # com aviso na tela não há quadro novo: espera mais e não gira a CPU
            tecla = cv2.waitKey(100 if tela.mensagem else 1) & 0xFF
            if tecla == TECLA_SAIR or _janela_fechada(JANELA_CATRACA):
                return 0
    finally:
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
        avaliar = qualidade.AvaliadorDeQualidade(AvaliadorDeVivacidade(), config.limiar_vivacidade)
        repositorio = RepositorioDeVetores(BANCO_PADRAO, cifrador)
    except (FileNotFoundError, ModeloCorrompido, sqlite3.Error) as erro:
        print(erro, file=sys.stderr)
        return 1
    camera = Camera(indice=config.camera_indice)
    cancelar = threading.Event()
    amostragem = Amostragem(
        camera,
        detector,
        avaliar,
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


def limpar(forcar: bool) -> int:
    if (PASTA_DADOS / CSV_FRAUDE).exists() and not RELATORIO_FRAUDE.exists() and not forcar:
        print(
            "Há uma coleta de fraude sem relatório: gere com scripts/medir_fraude.py relatorio antes de limpar, "
            "ou use --forcar para apagar mesmo assim.",
            file=sys.stderr,
        )
        return 1
    try:
        apagados = limpar_medicao(PASTA_DADOS)
    except PermissionError:
        print("Um arquivo da medição está em uso: feche a catraca ou o cadastro e rode de novo.", file=sys.stderr)
        return 1
    for arquivo in apagados:
        print(f"apagado: {arquivo.name}")
    print(f"{len(apagados)} arquivo(s) da medição apagado(s).")
    if not registrar_limpeza(RELATORIO_FRAUDE, len(apagados), datetime.now().strftime("%Y-%m-%d %H:%M")):
        print(f"{RELATORIO_FRAUDE.name} não existe; a limpeza não foi registrada no relatório.")
    return 0


def _mostrar_progresso(progresso: Progresso, cancelar: threading.Event) -> None:
    imagem = progresso.quadro.copy()
    desenhar_progresso(imagem, progresso)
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
    limpeza = comandos.add_parser("limpar-medicao", help="apaga o SQLite e os CSVs da medição")
    limpeza.add_argument("--forcar", action="store_true", help="apaga mesmo com coleta de fraude sem relatório")
    comandos.add_parser("api", help="sobe a API do face-service com a janela da catraca junto")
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
        return limpar(args.forcar)
    if args.comando == "api":
        return abrir_api(config)
    return 2


if __name__ == "__main__":
    sys.exit(main())
