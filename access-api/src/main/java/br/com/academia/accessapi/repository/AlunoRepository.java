package br.com.academia.accessapi.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

import br.com.academia.accessapi.model.Aluno;
import br.com.academia.accessapi.model.enums.SituacaoAluno;
import br.com.academia.accessapi.model.enums.SituacaoBiometria;

public interface AlunoRepository extends JpaRepository<Aluno, UUID> {

    boolean existsByCpfHash(String cpfHash);

    /** SELECT … FOR UPDATE: exclusão, revogação, consentimento, situação e fim do cadastro do rosto não se cruzam. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Aluno a where a.id = :id")
    Optional<Aluno> travar(UUID id);

    Optional<Aluno> findByCpfHash(String cpfHash);

    Page<Aluno> findBySituacaoNotAndNomeContainingIgnoreCase(SituacaoAluno situacao, String nome, Pageable pagina);

    /** Só o que a catraca precisa, sem decifrar CPF, telefone e e-mail (CMP-12). */
    Optional<AlunoParaAcesso> findParaAcessoById(UUID id);

    List<AlunoParaAcesso> findParaAcessoByIdIn(Collection<UUID> ids);

    /**
     * Contagem por situação e biometria numa consulta só (as duas roscas saem da mesma foto do banco), sem carregar
     * os alunos nem decifrar nada (REQ-19).
     */
    @Query("select a.situacao as situacao, a.biometria as biometria, count(a) as quantidade from Aluno a "
        + "where a.situacao <> :fora group by a.situacao, a.biometria")
    List<Contagem> contarPorSituacaoEBiometriaExceto(SituacaoAluno fora);

    interface Contagem {
        SituacaoAluno getSituacao();

        SituacaoBiometria getBiometria();

        long getQuantidade();
    }

    interface AlunoParaAcesso {
        UUID getId();

        String getNome();

        SituacaoAluno getSituacao();

        SituacaoBiometria getBiometria();
    }
}
