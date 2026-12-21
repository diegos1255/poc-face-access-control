package br.com.academia.accessapi.service;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import br.com.academia.accessapi.integration.face.FaceServiceClient;
import br.com.academia.accessapi.model.enums.SituacaoAluno;
import br.com.academia.accessapi.model.enums.SituacaoBiometria;
import br.com.academia.accessapi.repository.AlunoRepository;
import br.com.academia.accessapi.repository.PendenciaBiometriaRepository;
import br.com.academia.accessapi.repository.TentativaLoginRepository;

/**
 * A cada 60 s: tenta apagar no face-service os vetores das pendências vencidas (exclusão, revogação, compensação)
 * e apaga as tentativas de login com mais de 24 h (CMP-14). A cada falha o intervalo dobra até 1 h; nunca desiste.
 * As pendências são reservadas numa transação curta (próxima tentativa adiada) e o face-service é chamado fora dela:
 * nenhuma trava nem conexão fica presa enquanto ele demora.
 */
@Component
public class PendenciaBiometriaJob {

    static final Duration MAXIMO = Duration.ofMinutes(60);
    static final int POR_RODADA = 50;
    static final Duration RESERVA = Duration.ofMinutes(5);
    private static final Logger log = LoggerFactory.getLogger(PendenciaBiometriaJob.class);

    private final PendenciaBiometriaRepository pendencias;
    private final AlunoRepository alunos;
    private final TentativaLoginRepository tentativas;
    private final FaceServiceClient faceService;
    private final TransactionTemplate transacao;
    private final Clock relogio;

    public PendenciaBiometriaJob(PendenciaBiometriaRepository pendencias, AlunoRepository alunos,
            TentativaLoginRepository tentativas, FaceServiceClient faceService, TransactionTemplate transacao,
            Clock relogio) {
        this.pendencias = pendencias;
        this.alunos = alunos;
        this.tentativas = tentativas;
        this.faceService = faceService;
        this.transacao = transacao;
        this.relogio = relogio;
    }

    /** 1, 2, 4, 8, 16, 32 e depois sempre 60 min. */
    static Duration intervaloDepoisDe(int falhas) {
        if (falhas >= 7) {
            return MAXIMO;
        }
        return Duration.ofMinutes(1L << Math.max(falhas - 1, 0));
    }

    @Scheduled(fixedDelayString = "${academia.agendamento.intervalo:60s}",
        initialDelayString = "${academia.agendamento.intervalo:60s}")
    public void executar() {
        OffsetDateTime agora = OffsetDateTime.now(relogio);
        List<UUID> reservadas = transacao.execute(status -> {
            List<UUID> vencidas = pendencias.vencidas(agora, POR_RODADA);
            vencidas.forEach(alunoId -> pendencias.adiar(alunoId, agora.plus(RESERVA)));
            return vencidas;
        });
        for (UUID alunoId : reservadas == null ? List.<UUID>of() : reservadas) {
            tentar(alunoId, agora);
        }
        transacao.executeWithoutResult(status -> tentativas.apagarAntesDe(agora.minusHours(24)));
    }

    private void tentar(UUID alunoId, OffsetDateTime agora) {
        try {
            faceService.apagar(alunoId);
        } catch (RuntimeException e) {
            String erro = e.getClass().getSimpleName();
            Integer falhas = transacao.execute(status -> {
                if (pendencias.somarTentativa(alunoId, erro) == 0) {
                    return null; // resolvida no meio por um cadastro (PendenciasAntesDoCadastro ou o do próprio aluno)
                }
                int total = pendencias.tentativasDa(alunoId).orElse(1);
                pendencias.adiar(alunoId, agora.plus(intervaloDepoisDe(total)));
                return total;
            });
            if (falhas == null) {
                log.info("pendencia ja resolvida por outro caminho aluno_id={}", alunoId);
            } else {
                log.warn("pendencia falhou de novo aluno_id={} tentativas={} erro={}", alunoId, falhas, erro);
            }
            return;
        }
        transacao.executeWithoutResult(status -> {
            if (pendencias.remover(alunoId) == 0) {
                // um cadastro do rosto terminou no meio e já tirou a pendência: os vetores dele podem ter sido
                // apagados agora; o aluno volta a PENDENTE (nega a catraca) em vez de ficar CADASTRADA sem vetor
                // (aluno excluído: quem tirou a pendência foi a limpeza antes de outro cadastro; nada a corrigir)
                alunos.travar(alunoId)
                    .filter(a -> a.getSituacao() != SituacaoAluno.EXCLUIDO
                        && a.getBiometria() == SituacaoBiometria.CADASTRADA)
                    .ifPresent(a -> {
                        a.setBiometria(SituacaoBiometria.PENDENTE);
                        log.warn("pendencia ja removida por um cadastro; biometria volta a pendente aluno_id={}",
                            alunoId);
                    });
            } else {
                log.info("pendencia resolvida aluno_id={}", alunoId);
            }
        });
    }
}
