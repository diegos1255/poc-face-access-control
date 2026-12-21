package br.com.academia.accessapi.dto;

import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;

/** JS-14; `outroAlunoId` só no 409 ROSTO_DE_OUTRO_ALUNO (REQ-16, extensão da JS-14 só para esse código). */
public record ErroResposta(String timestamp, int status, String code, String message, List<CampoErro> fieldErrors,
        @JsonInclude(JsonInclude.Include.NON_NULL) UUID outroAlunoId) {

    public ErroResposta(String timestamp, int status, String code, String message, List<CampoErro> fieldErrors) {
        this(timestamp, status, code, message, fieldErrors, null);
    }
}
