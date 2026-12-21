package br.com.academia.accessapi.exception;

import java.util.UUID;

import org.springframework.http.HttpStatus;

import lombok.Getter;

/** Regra violada ou erro previsível: vira {timestamp, status, code, message, fieldErrors} no advice (JS-14). */
@Getter
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String codigo;
    /** Só no 409 ROSTO_DE_OUTRO_ALUNO (REQ-16). */
    private final UUID outroAlunoId;

    public ApiException(HttpStatus status, String codigo, String mensagem) {
        this(status, codigo, mensagem, null);
    }

    public ApiException(HttpStatus status, String codigo, String mensagem, UUID outroAlunoId) {
        super(mensagem);
        this.status = status;
        this.codigo = codigo;
        this.outroAlunoId = outroAlunoId;
    }

    public static ApiException naoEncontrado(String mensagem) {
        return new ApiException(HttpStatus.NOT_FOUND, "NAO_ENCONTRADO", mensagem);
    }
}
