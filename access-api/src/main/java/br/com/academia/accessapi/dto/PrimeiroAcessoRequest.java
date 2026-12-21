package br.com.academia.accessapi.dto;

import br.com.academia.accessapi.dto.validacao.SenhaForte;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PrimeiroAcessoRequest(
        @NotBlank(message = "informe o nome") @Size(min = 3, max = 120, message = "nome com 3 a 120 caracteres") String nome,
        @NotBlank(message = "informe o e-mail") @Email(message = "e-mail inválido") @Size(max = 160, message = "e-mail acima de 160 caracteres") String email,
        @SenhaForte String senha) {

    public PrimeiroAcessoRequest {
        nome = nome == null ? null : nome.strip();
        email = email == null ? null : email.strip();
    }

    @Override
    public String toString() {
        return "PrimeiroAcessoRequest[***]"; // PJ-04: nem nome, nem e-mail, nem senha no log
    }
}
