package br.com.academia.accessapi.dto;

import java.time.OffsetDateTime;

public record ConsentimentoResposta(String versaoTermo, OffsetDateTime aceitoEm, OffsetDateTime revogadoEm,
        boolean vigente) {
}
