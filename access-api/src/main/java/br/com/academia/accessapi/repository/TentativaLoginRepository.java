package br.com.academia.accessapi.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.com.academia.accessapi.model.TentativaLogin;

public interface TentativaLoginRepository extends JpaRepository<TentativaLogin, Long> {

    List<TentativaLogin> findTop5ByEmailAndSucessoFalseAndOcorridaEmAfterOrderByOcorridaEmDesc(String email,
            OffsetDateTime depoisDe);

    Optional<TentativaLogin> findTopByEmailAndSucessoTrueOrderByOcorridaEmDesc(String email);

    @Modifying
    @Query("DELETE FROM TentativaLogin t WHERE t.ocorridaEm < :limite")
    int apagarAntesDe(@Param("limite") OffsetDateTime limite);
}
