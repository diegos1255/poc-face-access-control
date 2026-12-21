package br.com.academia.accessapi.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** O menu a que o endpoint pertence (REQ-17): sem ele no perfil de quem chama, 403 SEM_PERMISSAO. */
@Target({ ElementType.TYPE, ElementType.METHOD })
@Retention(RetentionPolicy.RUNTIME)
public @interface Menu {

    String value();
}
