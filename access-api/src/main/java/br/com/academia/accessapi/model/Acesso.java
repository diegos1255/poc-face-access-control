package br.com.academia.accessapi.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import br.com.academia.accessapi.model.enums.MotivoAcesso;
import br.com.academia.accessapi.model.enums.ResultadoAcesso;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Uma passagem na catraca (CMP-12): imutável, só com o aluno_id (PJ-05); as colunas são as da seção 4. */
@Getter
@NoArgsConstructor
@Entity
@Table(name = "acesso")
public class Acesso {

    @Id
    private UUID id;

    @Column(name = "aluno_id")
    private UUID alunoId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ResultadoAcesso resultado;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private MotivoAcesso motivo;

    @Column(precision = 4, scale = 3)
    private BigDecimal semelhanca;

    @Column(precision = 4, scale = 3)
    private BigDecimal vivacidade;

    @Column(name = "ocorrido_em", nullable = false)
    private OffsetDateTime ocorridoEm;

    public Acesso(UUID alunoId, ResultadoAcesso resultado, MotivoAcesso motivo, BigDecimal semelhanca,
            BigDecimal vivacidade, OffsetDateTime ocorridoEm) {
        this.id = UUID.randomUUID();
        this.alunoId = alunoId;
        this.resultado = resultado;
        this.motivo = motivo;
        this.semelhanca = semelhanca;
        this.vivacidade = vivacidade;
        this.ocorridoEm = ocorridoEm;
    }
}
