package br.com.academia.accessapi.dto.validacao;

import br.com.academia.accessapi.service.Cpf;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/** Recebe o CPF já sem ".", "-" e espaços (o record normaliza). Nulo fica para o @NotBlank. */
public class CpfValidoValidator implements ConstraintValidator<CpfValido, String> {

    @Override
    public boolean isValid(String cpf, ConstraintValidatorContext contexto) {
        return cpf == null || cpf.isEmpty() || Cpf.valido(cpf);
    }
}
