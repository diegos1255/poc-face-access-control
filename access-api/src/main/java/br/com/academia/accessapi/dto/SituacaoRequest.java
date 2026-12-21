package br.com.academia.accessapi.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record SituacaoRequest(
        @NotNull(message = "informe a situação")
        @Pattern(regexp = "ATIVO|INADIMPLENTE|INATIVO", message = "situação deve ser ATIVO, INADIMPLENTE ou INATIVO")
        String situacao) {
}
