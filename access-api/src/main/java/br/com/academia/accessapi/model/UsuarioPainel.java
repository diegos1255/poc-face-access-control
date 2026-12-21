package br.com.academia.accessapi.model;

import org.hibernate.annotations.DynamicUpdate;

import br.com.academia.accessapi.model.enums.Papel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@Entity
@DynamicUpdate // o UPDATE leva só as colunas alteradas: logout e desativação juntos não se apagam
@Table(name = "usuario_painel")
public class UsuarioPainel extends EntidadeBase {

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(nullable = false, length = 160, unique = true)
    private String email;

    @Column(name = "senha_hash", nullable = false, length = 100)
    private String senhaHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Papel papel;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(name = "sessao_versao", nullable = false)
    private int sessaoVersao;

    public void encerrarSessoes() {
        sessaoVersao++;
    }

    @Override
    public String toString() {
        return "UsuarioPainel[id=" + getId() + ", papel=" + papel + "]"; // PJ-04
    }
}
