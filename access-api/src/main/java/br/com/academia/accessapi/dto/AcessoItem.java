package br.com.academia.accessapi.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Uma linha da tela "Acessos". */
public record AcessoItem(UUID id, UUID alunoId, String primeiroNome, String resultado, String motivo,
        BigDecimal semelhanca, BigDecimal vivacidade, OffsetDateTime ocorridoEm) {
}
