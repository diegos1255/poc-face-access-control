package br.com.academia.accessapi.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Endpoint fora da regra de menus (D-14), sempre com o motivo: login, termo, os próprios menus, face-service. */
@Target({ ElementType.TYPE, ElementType.METHOD })
@Retention(RetentionPolicy.RUNTIME)
public @interface SemMenu {

    String value();
}
