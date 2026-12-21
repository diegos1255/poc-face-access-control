package br.com.academia.accessapi.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import br.com.academia.accessapi.model.TentativaLogin;

public interface TentativaLoginRepository extends JpaRepository<TentativaLogin, Long> {

    List<TentativaLogin> findTop5ByEmailAndSucessoFalseAndOcorridaEmAfterOrderByOcorridaEmDesc(String email,
            OffsetDateTime depoisDe);

    Optional<TentativaLogin> findTopByEmailAndSucessoTrueOrderByOcorridaEmDesc(String email);
}
