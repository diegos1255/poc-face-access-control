package br.com.academia.accessapi.service;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import br.com.academia.accessapi.exception.ApiException;
import br.com.academia.accessapi.integration.face.FaceServiceClient;
import br.com.academia.accessapi.repository.PendenciaBiometriaRepository;

/**
 * REQ-16 / D-12: antes de cadastrar um rosto, apaga na hora os vetores de outros alunos que esperam uma pendência
 * EXCLUSAO ou REVOGACAO, para o rosto de quem saiu não bloquear o cadastro. Cada pendência é relida com a trava do
 * job (pendência travada ou que sumiu é pulada); a primeira falha de conexão ou de prazo interrompe com 503.
 */
@Component
public class PendenciasAntesDoCadastro {

    private static final Logger log = LoggerFactory.getLogger(PendenciasAntesDoCadastro.class);

    private enum Resultado { PULADA, RESOLVIDA, FALHOU, FORA_DO_AR }

    private final PendenciaBiometriaRepository pendencias;
    private final FaceServiceClient faceService;
    private final TransactionTemplate transacao;
    private final Clock relogio;

    public PendenciasAntesDoCadastro(PendenciaBiometriaRepository pendencias, FaceServiceClient faceService,
            TransactionTemplate transacao, Clock relogio) {
        this.pendencias = pendencias;
        this.faceService = faceService;
        this.transacao = transacao;
        this.relogio = relogio;
    }

    public void resolver(UUID alunoDoCadastro) {
        for (UUID outro : transacao.execute(status -> pendencias.deOutrosAlunos(alunoDoCadastro))) {
            if (transacao.execute(status -> tentar(outro)) == Resultado.FORA_DO_AR) {
                throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "FACE_SERVICE_INDISPONIVEL",
                    "o serviço de reconhecimento não respondeu; confira se ele está rodando e tente de novo");
            }
        }
    }

    /** Numa transação: a trava da pendência fica até o DELETE (prazo de 2 s) terminar. */
    private Resultado tentar(UUID outro) {
        if (pendencias.travar(outro).isEmpty()) {
            return Resultado.PULADA;
        }
        try {
            faceService.apagar(outro);
        } catch (RuntimeException e) {
            String erro = e.getClass().getSimpleName();
            pendencias.somarTentativa(outro, erro);
            int falhas = pendencias.tentativasDa(outro).orElse(1);
            OffsetDateTime agora = OffsetDateTime.now(relogio);
            pendencias.adiarSemAntecipar(outro, agora.plus(PendenciaBiometriaJob.intervaloDepoisDe(falhas)));
            log.warn("pendencia antes do cadastro falhou aluno_id={} tentativas={} erro={}", outro, falhas, erro);
            return FaceServiceClient.foraDoAr(e) ? Resultado.FORA_DO_AR : Resultado.FALHOU;
        }
        pendencias.remover(outro);
        log.info("pendencia resolvida antes do cadastro aluno_id={}", outro);
        return Resultado.RESOLVIDA;
    }
}
