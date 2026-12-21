package br.com.academia.accessapi.dto;

import br.com.academia.accessapi.dto.validacao.CpfValido;
import br.com.academia.accessapi.service.Cpf;
import jakarta.validation.constraints.NotBlank;

public record BuscaCpfRequest(@NotBlank(message = "informe o CPF") @CpfValido String cpf) {

    public BuscaCpfRequest {
        cpf = Cpf.normalizar(cpf);
    }

    @Override
    public String toString() {
        return "BuscaCpfRequest[***]";
    }
}
