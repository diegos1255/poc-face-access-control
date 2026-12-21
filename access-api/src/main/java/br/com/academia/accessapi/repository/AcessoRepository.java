package br.com.academia.accessapi.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

import br.com.academia.accessapi.model.Acesso;

public interface AcessoRepository extends JpaRepository<Acesso, UUID> {

    List<Acesso> findByOcorridoEmGreaterThanEqualAndOcorridoEmLessThanOrderByOcorridoEmDesc(OffsetDateTime inicio,
            OffsetDateTime fim, Limit limite);

    List<Acesso> findByAlunoIdAndOcorridoEmGreaterThanEqualAndOcorridoEmLessThanOrderByOcorridoEmDesc(UUID alunoId,
            OffsetDateTime inicio, OffsetDateTime fim, Limit limite);
}
