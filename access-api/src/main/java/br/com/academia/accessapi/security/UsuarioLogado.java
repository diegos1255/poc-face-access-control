package br.com.academia.accessapi.security;

import java.util.UUID;

/** Quem está logado: o perfil vem do banco a cada pedido (REQ-17), nunca do token. */
public record UsuarioLogado(UUID id, String nome, UUID perfilId, String perfilCodigo, String perfilNome) {

    @Override
    public String toString() {
        return "UsuarioLogado[id=" + id + ", perfil=" + perfilCodigo + "]"; // PJ-04: sem nome
    }
}
