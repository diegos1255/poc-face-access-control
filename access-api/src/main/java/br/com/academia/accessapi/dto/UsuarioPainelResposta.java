package br.com.academia.accessapi.dto;

import java.util.UUID;

import br.com.academia.accessapi.model.enums.Papel;

public record UsuarioPainelResposta(UUID id, String nome, String email, Papel papel, boolean ativo) {

    @Override
    public String toString() {
        return "UsuarioPainelResposta[id=" + id + ", papel=" + papel + ", ativo=" + ativo + "]";
    }
}
