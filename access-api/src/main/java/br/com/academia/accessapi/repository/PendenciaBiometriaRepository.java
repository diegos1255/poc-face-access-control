package br.com.academia.accessapi.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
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

    /** As vencidas, travadas até o fim da transação; outra execução do job pula as travadas. */
    @Query(value = """
        SELECT aluno_id FROM pendencia_biometria WHERE proxima_tentativa <= :agora
        ORDER BY proxima_tentativa LIMIT :limite FOR UPDATE SKIP LOCKED
        """, nativeQuery = true)
    List<UUID> vencidas(@Param("agora") OffsetDateTime agora, @Param("limite") int limite);

    /**
     * EXCLUSAO e REVOGACAO dos outros alunos: os vetores deles podem bloquear o cadastro de um rosto (REQ-16). A
     * REVOGACAO de quem já deu novo aceite fica para o próprio cadastro dele (que troca os vetores), para não apagar
     * um rosto que ele pode estar cadastrando agora.
     */
    @Query(value = """
        SELECT aluno_id FROM pendencia_biometria WHERE tipo IN ('EXCLUSAO', 'REVOGACAO') AND aluno_id <> :alunoId
        AND NOT (tipo = 'REVOGACAO' AND EXISTS (SELECT 1 FROM consentimento c WHERE c.aluno_id = pendencia_biometria.aluno_id AND c.revogado_em IS NULL))
        ORDER BY criada_em
        """, nativeQuery = true)
    List<UUID> deOutrosAlunos(@Param("alunoId") UUID alunoId);

    /** Relê a pendência com a trava do job; vazia se ela sumiu ou se o job está com ela. */
    @Query(value = """
        SELECT aluno_id FROM pendencia_biometria WHERE aluno_id = :alunoId AND tipo IN ('EXCLUSAO', 'REVOGACAO')
        AND NOT (tipo = 'REVOGACAO' AND EXISTS (SELECT 1 FROM consentimento c WHERE c.aluno_id = pendencia_biometria.aluno_id AND c.revogado_em IS NULL))
        FOR UPDATE SKIP LOCKED
        """, nativeQuery = true)
    List<UUID> travar(@Param("alunoId") UUID alunoId);

    @Modifying
    @Query(value = "DELETE FROM pendencia_biometria WHERE aluno_id = :alunoId", nativeQuery = true)
    int remover(@Param("alunoId") UUID alunoId);

    @Modifying
    @Query(value = "UPDATE pendencia_biometria SET tentativas = tentativas + 1, ultimo_erro = :erro WHERE aluno_id = :alunoId",
        nativeQuery = true)
    int somarTentativa(@Param("alunoId") UUID alunoId, @Param("erro") String erro);

    @Query(value = "SELECT tentativas FROM pendencia_biometria WHERE aluno_id = :alunoId", nativeQuery = true)
    Optional<Integer> tentativasDa(@Param("alunoId") UUID alunoId);

    /** Como `adiar`, sem trazer para antes uma data já mais longe (ex.: a reserva de 5 min do job). */
    @Modifying
    @Query(value = """
        UPDATE pendencia_biometria SET proxima_tentativa = GREATEST(proxima_tentativa, :quando) WHERE aluno_id = :alunoId
        """, nativeQuery = true)
    void adiarSemAntecipar(@Param("alunoId") UUID alunoId, @Param("quando") OffsetDateTime quando);

    @Modifying
    @Query(value = "UPDATE pendencia_biometria SET proxima_tentativa = :quando WHERE aluno_id = :alunoId",
        nativeQuery = true)
    void adiar(@Param("alunoId") UUID alunoId, @Param("quando") OffsetDateTime quando);
}
