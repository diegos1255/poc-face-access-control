package br.com.academia.accessapi.repository;

import java.time.OffsetDateTime;
import java.util.UUID;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import br.com.academia.accessapi.model.Aluno;

/** Pendências de apagar vetores no face-service (CMP-14). Upsert: EXCLUSAO sobrescreve as outras e nunca é trocada. */
public interface PendenciaBiometriaRepository extends Repository<Aluno, UUID> {

    @Modifying
    @Query(value = """
        INSERT INTO pendencia_biometria (aluno_id, tipo, criada_em, tentativas, proxima_tentativa, ultimo_erro)
        VALUES (:alunoId, :tipo, :agora, 0, :agora, :erro)
        ON CONFLICT (aluno_id) DO UPDATE SET
            tipo = CASE WHEN pendencia_biometria.tipo = 'EXCLUSAO' THEN 'EXCLUSAO' ELSE EXCLUDED.tipo END,
            proxima_tentativa = EXCLUDED.proxima_tentativa,
            ultimo_erro = EXCLUDED.ultimo_erro
        """, nativeQuery = true)
    void registrar(@Param("alunoId") UUID alunoId, @Param("tipo") String tipo, @Param("agora") OffsetDateTime agora,
            @Param("erro") String erro);

    @Modifying
    @Query(value = "DELETE FROM pendencia_biometria WHERE aluno_id = :alunoId AND tipo IN ('COMPENSACAO', 'REVOGACAO')",
        nativeQuery = true)
    int removerCompensacaoERevogacao(@Param("alunoId") UUID alunoId);

    @Query(value = "SELECT tipo FROM pendencia_biometria WHERE aluno_id = :alunoId", nativeQuery = true)
    String tipoDa(@Param("alunoId") UUID alunoId);
}
