package br.com.academia.accessapi.dto.validacao;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

/** Pelo menos 10 caracteres, no máximo 72 bytes em UTF-8 (limite do BCrypt), com letra e número. */
@Documented
@Constraint(validatedBy = SenhaForteValidator.class)
@Target({ ElementType.FIELD, ElementType.RECORD_COMPONENT, ElementType.PARAMETER })
@Retention(RetentionPolicy.RUNTIME)
public @interface SenhaForte {

    String message() default "senha inválida";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
