package br.com.academia.accessapi.service;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import br.com.academia.accessapi.dto.ConsentimentoResposta;
import br.com.academia.accessapi.exception.ApiException;
import br.com.academia.accessapi.integration.face.FaceServiceClient;
import br.com.academia.accessapi.mapper.AlunoMapper;
import br.com.academia.accessapi.model.Aluno;
import br.com.academia.accessapi.model.Consentimento;
import br.com.academia.accessapi.model.enums.SituacaoAluno;
import br.com.academia.accessapi.model.enums.SituacaoBiometria;
import br.com.academia.accessapi.model.enums.TipoPendencia;
import br.com.academia.accessapi.repository.AlunoRepository;
import br.com.academia.accessapi.repository.ConsentimentoRepository;
import br.com.academia.accessapi.repository.PendenciaBiometriaRepository;
import br.com.academia.accessapi.security.UsuarioAtual;

/**
 * Exclusão do aluno e revogação do consentimento (CMP-14, LGPD). O dado pessoal some primeiro, numa transação (D-9);
 * os vetores, depois, pelo face-service; se ele não responder, fica a pendência para o job.
 */
@Service
public class ExclusaoService {

    public static final String NOME_EXCLUIDO = "EXCLUÍDO";
    private static final Logger log = LoggerFactory.getLogger(ExclusaoService.class);

    private final AlunoRepository alunos;
    private final ConsentimentoRepository consentimentos;
    private final PendenciaBiometriaRepository pendencias;
    private final FaceServiceClient faceService;
    private final TermoService termo;
    private final UsuarioAtual usuarioAtual;
    private final AlunoMapper mapper;
    private final TransactionTemplate transacao;
    private final Clock relogio;

    public ExclusaoService(AlunoRepository alunos, ConsentimentoRepository consentimentos,
            PendenciaBiometriaRepository pendencias, FaceServiceClient faceService, TermoService termo,
            UsuarioAtual usuarioAtual, AlunoMapper mapper, TransactionTemplate transacao, Clock relogio) {
        this.alunos = alunos;
        this.consentimentos = consentimentos;
        this.pendencias = pendencias;
        this.faceService = faceService;
        this.termo = termo;
        this.usuarioAtual = usuarioAtual;
        this.mapper = mapper;
        this.transacao = transacao;
        this.relogio = relogio;
    }

    /** true quando os vetores já foram apagados (204); false quando ficaram para o job (202). */
    public boolean excluir(UUID id) {
        boolean jaExcluido = Boolean.TRUE.equals(transacao.execute(status -> {
            Aluno aluno = buscar(id);
            if (aluno.getSituacao() == SituacaoAluno.EXCLUIDO) {
                return true;
            }
            aluno.setNome(NOME_EXCLUIDO);
            aluno.setCpf(null);
            aluno.setTelefone(null);
            aluno.setEmail(null);
            aluno.setCpfHash("excluido-" + id);
            aluno.setSituacao(SituacaoAluno.EXCLUIDO);
            revogarVigente(id);
            return false;
        }));
        if (jaExcluido) {
            return true; // idempotente: uma pendência que sobrou continua com o job
        }
        log.info("aluno excluido aluno_id={}", id);
        return apagarVetores(id, TipoPendencia.EXCLUSAO);
    }

    public void revogar(UUID id) {
        transacao.executeWithoutResult(status -> {
            Aluno aluno = buscar(id);
            if (aluno.getSituacao() == SituacaoAluno.EXCLUIDO) {
                throw AlunoService.alunoExcluido();
            }
            revogarVigente(id);
            aluno.setBiometria(SituacaoBiometria.PENDENTE);
        });
        log.info("consentimento revogado aluno_id={}", id);
        apagarVetores(id, TipoPendencia.REVOGACAO);
    }

    public ConsentimentoResposta novoConsentimento(UUID id, String versaoTermo) {
        if (!termo.versaoVigente().equals(versaoTermo)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "TERMO_DESATUALIZADO",
                "o termo aceito não é a versão vigente; mostre o termo atual ao aluno");
        }
        UUID logado = usuarioAtual.obter().id();
        return transacao.execute(status -> {
            Aluno aluno = buscar(id);
            if (aluno.getSituacao() == SituacaoAluno.EXCLUIDO) {
                throw AlunoService.alunoExcluido();
            }
            boolean vigente = consentimentos.findTopByAlunoIdOrderByAceitoEmDesc(id).map(Consentimento::vigente)
                .orElse(false);
            if (vigente) {
                throw new ApiException(HttpStatus.CONFLICT, "CONSENTIMENTO_JA_VIGENTE",
                    "o aluno já tem um consentimento vigente");
            }
            var novo = consentimentos.save(new Consentimento(id, versaoTermo, OffsetDateTime.now(relogio), logado));
            log.info("consentimento registrado aluno_id={}", id);
            return mapper.paraResposta(novo);
        });
    }

    private void revogarVigente(UUID id) {
        consentimentos.findTopByAlunoIdOrderByAceitoEmDesc(id).filter(Consentimento::vigente)
            .ifPresent(c -> c.setRevogadoEm(OffsetDateTime.now(relogio)));
    }

    private boolean apagarVetores(UUID id, TipoPendencia tipo) {
        try {
            faceService.apagar(id);
            transacao.executeWithoutResult(status -> pendencias.remover(id));
            return true;
        } catch (RuntimeException e) {
            String erro = e.getClass().getSimpleName();
            log.warn("vetores nao apagados; pendencia registrada aluno_id={} tipo={} erro={}", id, tipo, erro);
            transacao.executeWithoutResult(status ->
                pendencias.registrar(id, tipo.name(), OffsetDateTime.now(relogio), erro));
            return false;
        }
    }

    private Aluno buscar(UUID id) {
        return alunos.travar(id).orElseThrow(() -> ApiException.naoEncontrado("aluno não encontrado"));
    }
}
