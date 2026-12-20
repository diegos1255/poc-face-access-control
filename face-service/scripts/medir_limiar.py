"""Medição do erro e escolha do limiar de semelhança (REQ-05).

1. Cadastre as pessoas com apelidos genéricos:   python -m face_service cadastrar p01
2. Colete 10 passagens de cada pessoa (cadastradas e pelo menos 2 não cadastradas):
       python scripts/medir_limiar.py coletar --pessoa p01 --cadastrada --luz clara
       python scripts/medir_limiar.py coletar --pessoa p08 --nao-cadastrada --luz clara
   Na janela, a pessoa se aproxima da câmera e a tecla ESPAÇO registra a passagem; q encerra.
3. Gere o relatório e o limiar:   python scripts/medir_limiar.py relatorio --consentiram 7
   Grava docs/medicoes/limiar.md; termina com código 2 se não há limiar seguro na faixa 0,30–0,60.
4. No fim da F5: python -m face_service limpar-medicao (apaga o SQLite e os CSVs).
"""

import argparse
import sys
import time
from collections.abc import Sequence
from pathlib import Path

import numpy as np

from face_service.medicao import Passagem, gerar_relatorio, gravar_csv, ler_csv
from face_service.repositorio import PASTA_DADOS

RAIZ = Path(__file__).resolve().parents[2]
CSV_PADRAO = PASTA_DADOS / "medicao-limiar.csv"
RELATORIO_PADRAO = RAIZ / "docs" / "medicoes" / "limiar.md"
JANELA = "Medição"
TECLA_ESPACO = 32
TECLA_SAIR = ord("q")


def semelhancas(
    vetor: np.ndarray, vetores: Sequence[tuple[str, np.ndarray]], proprio_id: str | None
) -> tuple[float | None, float | None]:
    """(melhor semelhança com os próprios vetores, melhor com os de outras pessoas); None quando não há."""
    certas = [float(v @ vetor) for aluno_id, v in vetores if aluno_id == proprio_id]
    erradas = [float(v @ vetor) for aluno_id, v in vetores if aluno_id != proprio_id]
    return (max(certas) if certas else None, max(erradas) if erradas else None)


def conferir_situacao(pessoa: str, cadastrada: bool, proprio_id: str | None, apelidos: Sequence[str]) -> str | None:
    """Erro quando o que o operador disse não bate com o banco (apelido digitado errado distorce a medição)."""
    if cadastrada and proprio_id is None:
        return f"{pessoa} não está cadastrada. Apelidos cadastrados: {', '.join(sorted(apelidos)) or 'nenhum'}"
    if not cadastrada and proprio_id is not None:
        return f"{pessoa} já está cadastrada; use --cadastrada ou outro apelido"
    return None


def relatorio(consentiram: int, csv: Path, saida: Path) -> int:
    if not csv.exists():
        print(f"{csv} não existe: rode o coletar antes.", file=sys.stderr)
        return 1
    try:
        texto, limiar = gerar_relatorio(ler_csv(csv), consentiram)
    except ValueError as erro:
        print(erro, file=sys.stderr)
        return 1
    saida.parent.mkdir(parents=True, exist_ok=True)
    saida.write_text(texto, encoding="utf-8")
    print(f"Relatório gravado em {saida}.")
    if limiar is None:
        print("Sem limiar escolhido; veja o motivo no relatório.", file=sys.stderr)
        return 2
    print(f"Limiar escolhido. No .env e no .env.example: LIMIAR_SEMELHANCA={limiar}")
    return 0


def coletar(pessoa: str, cadastrada: bool, luz: str, passagens: int, csv: Path) -> int:
    import sqlite3

    import cv2

    from face_service.camera import AbrindoCamera, Camera, CameraIndisponivel
    from face_service.catraca import AMARELO, desenhar_rosto
    from face_service.config import Config
    from face_service.cripto import ChaveInvalida, CifradorDeVetor, chave_de_base64
    from face_service.detector import DetectorDeRosto
    from face_service.reconhecedor import Reconhecedor, Vetorizador
    from face_service.repositorio import BANCO_PADRAO, RepositorioDeVetores, VetoresIlegiveis, normalizar_apelido

    pessoa = normalizar_apelido(pessoa)
    try:
        config = Config.carregar()
        repositorio = RepositorioDeVetores(BANCO_PADRAO, CifradorDeVetor(chave_de_base64(config.biometria_chave)))
        try:
            proprio_id = repositorio.id_do_apelido(pessoa)
            apelidos = list(repositorio.apelidos().values())
            vetores = repositorio.carregar()
        finally:
            repositorio.fechar()
        detector, vetorizador = DetectorDeRosto(), Vetorizador()
    except (ValueError, ChaveInvalida, VetoresIlegiveis, FileNotFoundError, sqlite3.Error) as erro:
        print(erro, file=sys.stderr)
        return 1
    erro_situacao = conferir_situacao(pessoa, cadastrada, proprio_id, apelidos)
    if erro_situacao:
        print(erro_situacao, file=sys.stderr)
        return 1
    reconhecedor = Reconhecedor(limiar=config.limiar_semelhanca)
    reconhecedor.carregar(vetores)
    camera = Camera(indice=config.camera_indice)
    camera.iniciar()
    registradas: list[Passagem] = []
    situacao = "cadastrada" if cadastrada else "nao cadastrada"
    try:
        while len(registradas) < passagens:
            try:
                quadro = camera.ler().copy()
            except AbrindoCamera:
                continue
            rosto = detector.detectar_maior(quadro)
            tela = quadro.copy()
            if rosto is not None:
                desenhar_rosto(tela, rosto)
            texto = f"{pessoa} ({situacao}): {len(registradas)} de {passagens} - ESPACO registra, q sai"
            cv2.putText(tela, texto, (16, 36), cv2.FONT_HERSHEY_SIMPLEX, 0.8, AMARELO, 2)
            cv2.imshow(JANELA, tela)
            tecla = cv2.waitKey(1) & 0xFF
            if tecla == TECLA_SAIR:
                break
            if tecla == TECLA_ESPACO and rosto is not None:
                # mesmo caminho da catraca, sem desenho nem tecla: detecção, vetor e 1:N
                inicio = time.perf_counter()
                rosto = detector.detectar_maior(quadro)
                vetor = vetorizador(quadro, rosto)
                reconhecedor.identificar(vetor)
                tempo_ms = (time.perf_counter() - inicio) * 1000
                certa, errada = semelhancas(vetor, vetores, proprio_id)
                registradas.append(Passagem(pessoa, cadastrada, certa, errada, round(tempo_ms, 1), luz))
    except CameraIndisponivel:
        print("Câmera indisponível.", file=sys.stderr)
    finally:
        camera.fechar()
        cv2.destroyAllWindows()
    if registradas:
        gravar_csv(csv, registradas)
    print(f"{len(registradas)} passagens de {pessoa} gravadas em {csv.name}.")
    return 0 if len(registradas) == passagens else 1


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Medição do limiar de semelhança (REQ-05)")
    comandos = parser.add_subparsers(dest="comando", required=True)
    coleta = comandos.add_parser("coletar", help="registra as passagens de uma pessoa")
    coleta.add_argument("--pessoa", required=True, help="apelido genérico, ex.: p01")
    situacao = coleta.add_mutually_exclusive_group(required=True)
    situacao.add_argument("--cadastrada", dest="cadastrada", action="store_true")
    situacao.add_argument("--nao-cadastrada", dest="cadastrada", action="store_false")
    coleta.add_argument("--luz", choices=["clara", "pouca"], required=True)
    coleta.add_argument("--passagens", type=int, default=10)
    coleta.add_argument("--csv", type=Path, default=CSV_PADRAO)
    rel = comandos.add_parser("relatorio", help="calcula as taxas, escolhe o limiar e grava o relatório")
    rel.add_argument("--consentiram", type=int, required=True, help="quantas pessoas deram o de acordo")
    rel.add_argument("--csv", type=Path, default=CSV_PADRAO)
    rel.add_argument("--saida", type=Path, default=RELATORIO_PADRAO)
    args = parser.parse_args(argv)
    if args.comando == "coletar":
        return coletar(args.pessoa, args.cadastrada, args.luz, args.passagens, args.csv)
    return relatorio(args.consentiram, args.csv, args.saida)


if __name__ == "__main__":
    sys.exit(main())
