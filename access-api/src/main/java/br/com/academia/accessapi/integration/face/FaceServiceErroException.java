package br.com.academia.accessapi.integration.face;

import lombok.Getter;

/** Resposta de erro do face-service repassada com o mesmo status e código (409, 422, 503). */
@Getter
public class FaceServiceErroException extends RuntimeException {

    private final int status;
    private final String codigo;

    public FaceServiceErroException(int status, String codigo, String mensagem) {
        super(mensagem);
        this.status = status;
        this.codigo = codigo;
    }
}
