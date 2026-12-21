package br.com.academia.accessapi.dto;

/** O perfil de quem está logado, em /api/auth/estado e no login (REQ-17). */
public record PerfilResumo(String codigo, String nome) {
}
