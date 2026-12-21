package br.com.academia.accessapi.exception;

import org.springframework.http.HttpStatus;

import lombok.Getter;

/** Regra violada ou erro previsível: vira {timestamp, status, code, message, fieldErrors} no advice (JS-14). */
@Getter
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String codigo;

    public ApiException(HttpStatus status, String codigo, String mensagem) {
        super(mensagem);
        this.status = status;
        this.codigo = codigo;
    }

    public static ApiException naoEncontrado(String mensagem) {
        return new ApiException(HttpStatus.NOT_FOUND, "NAO_ENCONTRADO", mensagem);
    }
}
