package br.com.academia.accessapi.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import br.com.academia.accessapi.model.Aluno;
import br.com.academia.accessapi.model.enums.SituacaoAluno;

public interface AlunoRepository extends JpaRepository<Aluno, UUID> {

    boolean existsByCpfHash(String cpfHash);

    Optional<Aluno> findByCpfHash(String cpfHash);

    Page<Aluno> findBySituacaoNotAndNomeContainingIgnoreCase(SituacaoAluno situacao, String nome, Pageable pagina);
}
