package br.com.academia.accessapi.service;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import br.com.academia.accessapi.dto.BiometriaResposta;
import br.com.academia.accessapi.exception.ApiException;
import br.com.academia.accessapi.integration.face.FaceServiceClient;
import br.com.academia.accessapi.integration.face.FaceServiceErroException;
import br.com.academia.accessapi.integration.face.FaceServiceIndisponivelException;
import br.com.academia.accessapi.integration.face.FaceServiceTimeoutException;
import br.com.academia.accessapi.model.enums.SituacaoAluno;
import br.com.academia.accessapi.model.enums.SituacaoBiometria;
import br.com.academia.accessapi.model.enums.TipoPendencia;
import br.com.academia.accessapi.repository.AlunoRepository;
import br.com.academia.accessapi.repository.ConsentimentoRepository;
import br.com.academia.accessapi.repository.PendenciaBiometriaRepository;

/**
 * Cadastro do rosto pelo face-service (CMP-10 e CMP-13). A chamada de até 30 s fica fora de transação: o banco só é
 * tocado antes (conferência) e depois (resultado), em transações curtas.
 */
@Service
public class BiometriaService {

    private static final Logger log = LoggerFactory.getLogger(BiometriaService.class);

    private final AlunoRepository alunos;
    private final ConsentimentoRepository consentimentos;
    private final PendenciaBiometriaRepository pendencias;
    private final FaceServiceClient faceService;
    private final TransactionTemplate transacao;
    private final Clock relogio;
    private final PendenciasAntesDoCadastro pendenciasDeOutros;

    public BiometriaService(AlunoRepository alunos, ConsentimentoRepository consentimentos,
            PendenciaBiometriaRepository pendencias, FaceServiceClient faceService, TransactionTemplate transacao,
            Clock relogio, PendenciasAntesDoCadastro pendenciasDeOutros) {
        this.pendenciasDeOutros = pendenciasDeOutros;
        this.alunos = alunos;
        this.consentimentos = consentimentos;
        this.pendencias = pendencias;
        this.faceService = faceService;
        this.transacao = transacao;
        this.relogio = relogio;
    }

    public BiometriaResposta cadastrar(UUID alunoId, boolean substituir) {
        boolean substituirNoFaceService = Boolean.TRUE.equals(transacao.execute(status -> conferir(alunoId, substituir)));
        pendenciasDeOutros.resolver(alunoId);
        int amostras;
        try {
            amostras = faceService.cadastrar(alunoId, substituirNoFaceService);
        } catch (FaceServiceTimeoutException e) {
            compensar(alunoId);
            // com os vetores apagados (ou a apagar pelo job), o aluno fica sem rosto, mesmo se já estava CADASTRADA
            transacao.executeWithoutResult(status ->
                alunos.findById(alunoId).ifPresent(a -> a.setBiometria(SituacaoBiometria.PENDENTE)));
            throw indisponivel();
        } catch (FaceServiceIndisponivelException e) {
            // a mensagem é montada no client, sem dado pessoal (ex.: "face-service respondeu 401 TOKEN_INVALIDO")
            log.warn("face-service indisponível aluno_id={} causa={}", alunoId, e.getMessage());
            throw indisponivel();
        } catch (FaceServiceErroException e) {
            if (e.getOutroAlunoId() != null) {
                log.warn("cadastro do rosto recusado code={} aluno_id={} outro_aluno_id={}", e.getCodigo(), alunoId,
                    e.getOutroAlunoId());
            }
            throw new ApiException(HttpStatus.valueOf(e.getStatus()), e.getCodigo(), e.getMessage(),
                e.getOutroAlunoId());
        }
        boolean aindaPode = Boolean.TRUE.equals(transacao.execute(status -> {
            var aluno = alunos.travar(alunoId).orElse(null);
            if (aluno == null || aluno.getSituacao() == SituacaoAluno.EXCLUIDO || semConsentimento(alunoId)) {
                return false;
            }
            aluno.setBiometria(SituacaoBiometria.CADASTRADA);
            pendencias.removerCompensacaoERevogacao(alunoId);
            return true;
        }));
        if (!aindaPode) {
            // excluído ou revogado durante a captura: os vetores recém-gravados não têm base legal (PJ-05)
            compensar(alunoId);
            log.warn("cadastro do rosto descartado; aluno excluido ou sem consentimento aluno_id={}", alunoId);
            throw new ApiException(HttpStatus.CONFLICT, "CADASTRO_CANCELADO",
                "o aluno foi excluído ou revogou o consentimento durante o cadastro; o rosto foi descartado");
        }
        log.info("biometria cadastrada aluno_id={} amostras={}", alunoId, amostras);
        return new BiometriaResposta(amostras);
    }

    /** PENDENTE: sempre substitui (sobras de um cadastro que não terminou); CADASTRADA: repassa o pedido. */
    private boolean conferir(UUID alunoId, boolean substituir) {
        var aluno = alunos.findById(alunoId).orElseThrow(() -> ApiException.naoEncontrado("aluno não encontrado"));
        if (aluno.getSituacao() == SituacaoAluno.EXCLUIDO) {
            throw AlunoService.alunoExcluido();
        }
        if (semConsentimento(alunoId)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "SEM_CONSENTIMENTO",
                "o aluno revogou o consentimento; registre um novo aceite antes de cadastrar o rosto");
        }
        return aluno.getBiometria() == SituacaoBiometria.PENDENTE || substituir;
    }

    private boolean semConsentimento(UUID alunoId) {
        return consentimentos.findTopByAlunoIdOrderByAceitoEmDesc(alunoId).map(c -> !c.vigente()).orElse(true);
    }

    /** O face-service pode ter gravado depois do prazo: apaga; se não der, fica a pendência para o job (CMP-14). */
    private void compensar(UUID alunoId) {
        try {
            faceService.apagar(alunoId);
            log.warn("cadastro do rosto sem resposta no prazo; vetores apagados aluno_id={}", alunoId);
        } catch (RuntimeException e) {
            String erro = e.getClass().getSimpleName();
            log.warn("compensação falhou; pendência registrada aluno_id={} erro={}", alunoId, erro);
            transacao.executeWithoutResult(status -> pendencias.registrar(alunoId, TipoPendencia.COMPENSACAO.name(),
                OffsetDateTime.now(relogio), erro));
        }
    }

    private static ApiException indisponivel() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "FACE_SERVICE_INDISPONIVEL",
            "o serviço de reconhecimento não respondeu; confira se ele está rodando e tente de novo");
    }
}
