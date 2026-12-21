package br.com.academia.accessapi.dto;

import jakarta.validation.constraints.NotNull;

public record AlterarUsuarioRequest(@NotNull(message = "informe ativo: true ou false") Boolean ativo) {
}
