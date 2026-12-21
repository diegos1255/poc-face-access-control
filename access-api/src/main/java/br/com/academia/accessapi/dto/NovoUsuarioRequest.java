package br.com.academia.accessapi.dto;

import br.com.academia.accessapi.dto.validacao.SenhaForte;
import br.com.academia.accessapi.model.enums.Papel;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record NovoUsuarioRequest(
        @NotBlank(message = "informe o nome") @Size(min = 3, max = 120, message = "nome com 3 a 120 caracteres") String nome,
        @NotBlank(message = "informe o e-mail") @Email(message = "e-mail inválido") @Size(max = 160, message = "e-mail acima de 160 caracteres") String email,
        @SenhaForte String senha,
        @NotNull(message = "informe o papel: ADMIN ou RECEPCAO") Papel papel) {

    public NovoUsuarioRequest {
        nome = nome == null ? null : nome.strip();
        email = email == null ? null : email.strip();
    }

    @Override
    public String toString() {
        return "NovoUsuarioRequest[papel=" + papel + "]";
    }
}
