package br.com.academia.accessapi.dto;

import java.util.UUID;

public record UsuarioPainelResposta(UUID id, String nome, String email, PerfilResposta perfil, boolean ativo) {

    @Override
    public String toString() {
        return "UsuarioPainelResposta[id=" + id + ", ativo=" + ativo + "]";
    }
}
