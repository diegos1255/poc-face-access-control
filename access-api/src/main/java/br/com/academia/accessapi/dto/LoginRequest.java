package br.com.academia.accessapi.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(@NotBlank(message = "informe o e-mail") @Size(max = 160, message = "e-mail com mais de 160 caracteres") String email,
        @NotBlank(message = "informe a senha") String senha) {

    @Override
    public String toString() {
        return "LoginRequest[***]";
    }
}
