package br.com.academia.accessapi.dto;

import java.util.UUID;

import br.com.academia.accessapi.model.enums.Papel;

public record UsuarioResposta(UUID id, String nome, Papel papel) {

    @Override
    public String toString() {
        return "UsuarioResposta[id=" + id + ", papel=" + papel + "]";
    }
}
