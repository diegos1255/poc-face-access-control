package br.com.academia.accessapi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Novo aceite depois de uma revogação (CMP-14). */
public record ConsentimentoRequest(
        @NotBlank(message = "informe a versão do termo")
        @Pattern(regexp = "\\d{4}-\\d{2}-v\\d+", message = "versão do termo no formato 2026-12-v1") String versaoTermo) {
}
