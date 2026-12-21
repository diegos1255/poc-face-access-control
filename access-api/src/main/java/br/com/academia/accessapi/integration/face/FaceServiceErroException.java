package br.com.academia.accessapi.integration.face;

import java.util.UUID;

import lombok.Getter;

/** Resposta de erro do face-service repassada com o mesmo status e código (409, 422, 503). */
@Getter
public class FaceServiceErroException extends RuntimeException {

    private final int status;
    private final String codigo;
    /** Só no 409 ROSTO_DE_OUTRO_ALUNO (REQ-16). */
    private final UUID outroAlunoId;

    public FaceServiceErroException(int status, String codigo, String mensagem, UUID outroAlunoId) {
        super(mensagem);
        this.status = status;
        this.codigo = codigo;
        this.outroAlunoId = outroAlunoId;
    }
}
