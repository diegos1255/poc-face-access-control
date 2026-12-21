package br.com.academia.accessapi.dto.validacao;

import java.nio.charset.StandardCharsets;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class SenhaForteValidator implements ConstraintValidator<SenhaForte, String> {

    static final int MINIMO_CARACTERES = 10;
    static final int MAXIMO_BYTES = 72;

    @Override
    public boolean isValid(String senha, ConstraintValidatorContext contexto) {
        String problema = problema(senha);
        if (problema == null) {
            return true;
        }
        contexto.disableDefaultConstraintViolation();
        contexto.buildConstraintViolationWithTemplate(problema).addConstraintViolation();
        return false;
    }

    static String problema(String senha) {
        if (senha == null || senha.isBlank()) {
            return "informe a senha";
        }
        if (senha.getBytes(StandardCharsets.UTF_8).length > MAXIMO_BYTES) {
            return "senha acima de 72 bytes";
        }
        if (senha.codePointCount(0, senha.length()) < MINIMO_CARACTERES) {
            return "senha com menos de 10 caracteres";
        }
        boolean temLetra = senha.codePoints().anyMatch(Character::isLetter);
        boolean temNumero = senha.codePoints().anyMatch(Character::isDigit);
        return temLetra && temNumero ? null : "senha precisa ter letra e número";
    }
}
