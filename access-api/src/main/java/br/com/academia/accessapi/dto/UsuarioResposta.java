package br.com.academia.accessapi.dto;

import java.util.UUID;

public record UsuarioResposta(UUID id, String nome, PerfilResumo perfil) {

    @Override
    public String toString() {
        return "UsuarioResposta[id=" + id + "]";
    }
}
