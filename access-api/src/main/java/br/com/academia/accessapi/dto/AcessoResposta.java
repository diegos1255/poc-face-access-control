package br.com.academia.accessapi.dto;

/** Decisão para a janela da catraca: só o primeiro nome (CMP-12). */
public record AcessoResposta(String resultado, String motivo, String primeiroNome) {
}
