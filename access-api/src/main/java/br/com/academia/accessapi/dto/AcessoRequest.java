package br.com.academia.accessapi.dto;

import java.math.BigDecimal;
import java.util.UUID;

import br.com.academia.accessapi.model.enums.MotivoReconhecimento;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

/** O que o face-service manda a cada passagem (seção 4): com OK, alunoId obrigatório; senão, nulo. */
public record AcessoRequest(
        UUID alunoId,
        @DecimalMin(value = "0", message = "semelhança entre 0 e 1") @DecimalMax(value = "1", message = "semelhança entre 0 e 1")
        BigDecimal semelhanca,
        @DecimalMin(value = "0", message = "vivacidade entre 0 e 1") @DecimalMax(value = "1", message = "vivacidade entre 0 e 1")
        BigDecimal vivacidade,
        @NotNull(message = "informe o motivo") MotivoReconhecimento motivo) {

    @AssertTrue(message = "com OK o alunoId é obrigatório; com DESCONHECIDO ou FRAUDE, nulo")
    public boolean isAlunoCoerente() {
        return motivo == null || (motivo == MotivoReconhecimento.OK) == (alunoId != null);
    }
}
