package br.com.academia.accessapi.repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import br.com.academia.accessapi.model.Acesso;
import br.com.academia.accessapi.model.enums.MotivoAcesso;
import br.com.academia.accessapi.model.enums.ResultadoAcesso;

public interface AcessoRepository extends JpaRepository<Acesso, UUID> {

    List<Acesso> findByOcorridoEmGreaterThanEqualAndOcorridoEmLessThanOrderByOcorridoEmDesc(OffsetDateTime inicio,
            OffsetDateTime fim, Limit limite);

    List<Acesso> findByAlunoIdAndOcorridoEmGreaterThanEqualAndOcorridoEmLessThanOrderByOcorridoEmDesc(UUID alunoId,
            OffsetDateTime inicio, OffsetDateTime fim, Limit limite);

    /** Passagens do período agrupadas por dia (no fuso dado), resultado e motivo: só contagens, sem aluno (REQ-19). */
    @Query(value = "SELECT CAST(ocorrido_em AT TIME ZONE :fuso AS date) AS dia, resultado, motivo, count(*) AS quantidade "
        + "FROM acesso WHERE ocorrido_em >= :inicio AND ocorrido_em < :fim GROUP BY 1, 2, 3", nativeQuery = true)
    List<ContagemDoDia> contarPorDia(OffsetDateTime inicio, OffsetDateTime fim, String fuso);

    interface ContagemDoDia {
        LocalDate getDia();

        ResultadoAcesso getResultado();

        MotivoAcesso getMotivo();

        long getQuantidade();
    }
}
