package br.com.academia.accessapi.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.academia.accessapi.model.Consentimento;

public interface ConsentimentoRepository extends JpaRepository<Consentimento, UUID> {

    /** O consentimento mais recente decide: revogado, o aluno não entra nem cadastra o rosto. */
    Optional<Consentimento> findTopByAlunoIdOrderByAceitoEmDesc(UUID alunoId);

    long countByAlunoId(UUID alunoId);
}
