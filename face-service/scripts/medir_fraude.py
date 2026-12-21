"""Medição de fraude: pessoa real x foto, tela e vídeo (REQ-06).

1. Colete 20 tentativas de cada tipo:
       python scripts/medir_fraude.py coletar --tipo real
       python scripts/medir_fraude.py coletar --tipo foto-celular
       python scripts/medir_fraude.py coletar --tipo foto-impressa
       python scripts/medir_fraude.py coletar --tipo video-celular
   Na janela, ESPAÇO começa uma tentativa: por até 5 s a vivacidade é avaliada quadro a quadro, como na catraca,
   até dar REAL (passaria para o 1:N) ou FRAUDE. q encerra.
2. Gere o relatório:   python scripts/medir_fraude.py relatorio --consentiram 1   (grava docs/medicoes/fraude.md)
3. Limpe:              python -m face_service limpar-medicao          (registra a limpeza no relatório)
"""

import argparse
import sys
import time
from pathlib import Path

from face_service.medicao import (
    CSV_FRAUDE,
    RELATORIO_FRAUDE,
    SEM_DECISAO,
    TIPOS_DE_TENTATIVA,
    TentativaFraude,
    decidir_tentativa,
    gerar_relatorio_fraude,
    gravar_csv_fraude,
    ler_csv_fraude,
)
from face_service.repositorio import PASTA_DADOS

CSV_PADRAO = PASTA_DADOS / CSV_FRAUDE
DURACAO_TENTATIVA_SEGUNDOS = 5.0
JANELA = "Medicao de fraude"
TECLA_ESPACO = 32
TECLA_SAIR = ord("q")


class TentativaEmAndamento:
    """Guarda a vivacidade de cada quadro (None = sem rosto) e decide com a mesma regra da catraca."""

    def __init__(self, limiar: float, quadros_reais: int, fim: float):
        self.limiar = limiar
        self.quadros_reais = quadros_reais
        self.fim = fim
        self.valores: list[float | None] = []

    def registrar(self, valor: float | None) -> None:
        self.valores.append(valor)

    def estado(self) -> str:
        return decidir_tentativa(self.valores, self.limiar, self.quadros_reais)

    def terminou(self, agora: float) -> bool:
        return self.estado() != SEM_DECISAO or agora >= self.fim

    def para_registro(self, tipo: str) -> TentativaFraude:
        return TentativaFraude(tipo, tuple(self.valores), self.limiar, self.quadros_reais)


def relatorio(consentiram: int, csv: Path, saida: Path) -> int:
    if not csv.exists():
        print(f"{csv} não existe: rode o coletar antes.", file=sys.stderr)
        return 1
    try:
        texto = gerar_relatorio_fraude(ler_csv_fraude(csv), consentiram)
    except ValueError as erro:
        print(erro, file=sys.stderr)
        return 1
    saida.parent.mkdir(parents=True, exist_ok=True)
    saida.write_text(texto, encoding="utf-8")
    print(f"Relatório gravado em {saida}.")
    return 0


def coletar(tipo: str, tentativas: int, csv: Path) -> int:
    import cv2

    from face_service.camera import AbrindoCamera, Camera, CameraIndisponivel
    from face_service.catraca import AMARELO, MSG_ABRINDO_CAMERA, desenhar_rosto, tela_de_aviso
    from face_service.config import Config
    from face_service.detector import DetectorDeRosto
    from face_service.modelos import ModeloCorrompido
    from face_service.vivacidade import AvaliadorDeVivacidade

    try:
        config = Config.carregar()
        detector, vivacidade = DetectorDeRosto(), AvaliadorDeVivacidade()
    except (ValueError, FileNotFoundError, ModeloCorrompido) as erro:
        print(erro, file=sys.stderr)
        return 1
    camera = Camera(indice=config.camera_indice)
    camera.iniciar()
    registradas: list[TentativaFraude] = []
    atual: TentativaEmAndamento | None = None
    try:
        while len(registradas) < tentativas:
            try:
                quadro = camera.ler().copy()
            except AbrindoCamera:
                cv2.imshow(JANELA, tela_de_aviso(MSG_ABRINDO_CAMERA))
                if (cv2.waitKey(100) & 0xFF) == TECLA_SAIR:
                    break
                continue
            rosto = detector.detectar_maior(quadro)
            if atual is not None:
                atual.registrar(vivacidade(quadro, rosto) if rosto is not None else None)
                if atual.terminou(time.monotonic()):
                    registradas.append(atual.para_registro(tipo))
                    atual = None
            if rosto is not None:
                desenhar_rosto(quadro, rosto)
            situacao = "avaliando..." if atual else "ESPACO comeca a tentativa, q sai"
            texto = f"{tipo}: {len(registradas)} de {tentativas} - {situacao}"
            cv2.putText(quadro, texto, (16, 36), cv2.FONT_HERSHEY_SIMPLEX, 0.8, AMARELO, 2)
            cv2.imshow(JANELA, quadro)
            tecla = cv2.waitKey(1) & 0xFF
            if tecla == TECLA_SAIR:
                break
            if tecla == TECLA_ESPACO and atual is None:
                fim = time.monotonic() + DURACAO_TENTATIVA_SEGUNDOS
                atual = TentativaEmAndamento(config.limiar_vivacidade, config.quadros_reais, fim)
    except CameraIndisponivel:
        print("Câmera indisponível.", file=sys.stderr)
    finally:
        camera.fechar()
        cv2.destroyAllWindows()
    if registradas:
        gravar_csv_fraude(csv, registradas)
    print(f"{len(registradas)} tentativa(s) de {tipo} gravada(s) em {csv.name}.")
    return 0 if len(registradas) == tentativas else 1


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Medição de fraude (REQ-06)")
    comandos = parser.add_subparsers(dest="comando", required=True)
    coleta = comandos.add_parser("coletar", help="registra as tentativas de um tipo")
    coleta.add_argument("--tipo", required=True, choices=list(TIPOS_DE_TENTATIVA))
    coleta.add_argument("--tentativas", type=int, default=20)
    coleta.add_argument("--csv", type=Path, default=CSV_PADRAO)
    rel = comandos.add_parser("relatorio", help="grava docs/medicoes/fraude.md")
    rel.add_argument("--consentiram", type=int, required=True, help="quantas pessoas deram o de acordo")
    rel.add_argument("--csv", type=Path, default=CSV_PADRAO)
    rel.add_argument("--saida", type=Path, default=RELATORIO_FRAUDE)
    args = parser.parse_args(argv)
    if args.comando == "coletar":
        return coletar(args.tipo, args.tentativas, args.csv)
    return relatorio(args.consentiram, args.csv, args.saida)


if __name__ == "__main__":
    sys.exit(main())
