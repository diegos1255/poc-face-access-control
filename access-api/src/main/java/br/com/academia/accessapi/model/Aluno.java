package br.com.academia.accessapi.model;

import java.util.UUID;

import org.hibernate.annotations.DynamicUpdate;

import br.com.academia.accessapi.exception.DadoIlegivelException;
import br.com.academia.accessapi.model.converter.CampoCifradoConverter;
import br.com.academia.accessapi.model.enums.SituacaoAluno;
import br.com.academia.accessapi.model.enums.SituacaoBiometria;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.PostLoad;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Nome em claro (D-6); CPF, telefone e e-mail cifrados com AES-256-GCM; busca por CPF só pelo HMAC (CMP-11). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@DynamicUpdate
@Table(name = "aluno")
public class Aluno extends EntidadeBase {

    @Column(nullable = false, length = 120)
    private String nome;

    @Convert(converter = CampoCifradoConverter.class)
    @Column(name = "cpf_cifrado")
    private String cpf;

    @Column(name = "cpf_hash", nullable = false, length = 80, unique = true)
    private String cpfHash;

    @Convert(converter = CampoCifradoConverter.class)
    @Column(name = "telefone_cifrado")
    private String telefone;

    @Convert(converter = CampoCifradoConverter.class)
    @Column(name = "email_cifrado")
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SituacaoAluno situacao = SituacaoAluno.ATIVO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SituacaoBiometria biometria = SituacaoBiometria.PENDENTE;

    @Column(name = "criado_por", nullable = false)
    private UUID criadoPor;

    @PostLoad
    void conferirDecifra() {
        if (CampoCifradoConverter.ILEGIVEL.equals(cpf) || CampoCifradoConverter.ILEGIVEL.equals(telefone)
                || CampoCifradoConverter.ILEGIVEL.equals(email)) {
            throw new DadoIlegivelException(getId());
        }
    }

    @Override
    public String toString() {
        return "Aluno[id=" + getId() + ", situacao=" + situacao + ", biometria=" + biometria + "]"; // PJ-04
    }
}
