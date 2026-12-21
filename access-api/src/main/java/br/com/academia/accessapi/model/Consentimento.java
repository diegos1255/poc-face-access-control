package br.com.academia.accessapi.model;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "consentimento")
public class Consentimento {

    @Id
    private UUID id;

    @Column(name = "aluno_id", nullable = false)
    private UUID alunoId;

    @Column(name = "versao_termo", nullable = false, length = 20)
    private String versaoTermo;

    @Column(name = "aceito_em", nullable = false)
    private OffsetDateTime aceitoEm;

    @Column(name = "revogado_em")
    private OffsetDateTime revogadoEm;

    @Column(name = "registrado_por", nullable = false)
    private UUID registradoPor;

    public Consentimento(UUID alunoId, String versaoTermo, OffsetDateTime aceitoEm, UUID registradoPor) {
        this.id = UUID.randomUUID();
        this.alunoId = alunoId;
        this.versaoTermo = versaoTermo;
        this.aceitoEm = aceitoEm;
        this.registradoPor = registradoPor;
    }

    public boolean vigente() {
        return revogadoEm == null;
    }
}
