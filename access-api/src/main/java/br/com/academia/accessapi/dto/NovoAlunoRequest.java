package br.com.academia.accessapi.dto;

import br.com.academia.accessapi.dto.validacao.CpfValido;
import br.com.academia.accessapi.service.Cpf;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Normaliza na entrada: nome sem espaços nas pontas, CPF e telefone só com dígitos, vazio vira nulo. */
public record NovoAlunoRequest(
        @NotBlank(message = "informe o nome") @Size(min = 3, max = 120, message = "nome com 3 a 120 caracteres") String nome,
        @NotBlank(message = "informe o CPF") @CpfValido String cpf,
        @Pattern(regexp = "\\d{10,11}", message = "telefone com 10 ou 11 dígitos") String telefone,
        @Email(message = "e-mail inválido") @Size(max = 160, message = "e-mail acima de 160 caracteres") String email,
        @NotNull(message = "o consentimento para a biometria é obrigatório")
        @AssertTrue(message = "o consentimento para a biometria é obrigatório") Boolean consentimentoBiometria,
        @NotBlank(message = "informe a versão do termo")
        @Pattern(regexp = "\\d{4}-\\d{2}-v\\d+", message = "versão do termo no formato 2026-12-v1") String versaoTermo) {

    public NovoAlunoRequest {
        nome = nome == null ? null : nome.strip();
        cpf = Cpf.normalizar(cpf);
        telefone = telefone == null || telefone.isBlank() ? null : telefone.replaceAll("\\D", "");
        email = email == null || email.isBlank() ? null : email.strip();
    }

    @Override
    public String toString() {
        return "NovoAlunoRequest[***]"; // PJ-04
    }
}
