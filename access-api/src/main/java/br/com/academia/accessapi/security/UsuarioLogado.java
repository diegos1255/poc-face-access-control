package br.com.academia.accessapi.security;

import java.util.UUID;

import br.com.academia.accessapi.model.enums.Papel;

public record UsuarioLogado(UUID id, String nome, Papel papel) {

    @Override
    public String toString() {
        return "UsuarioLogado[id=" + id + ", papel=" + papel + "]"; // PJ-04: sem nome
    }
}
