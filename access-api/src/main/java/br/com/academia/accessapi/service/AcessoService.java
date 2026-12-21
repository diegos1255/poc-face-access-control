package br.com.academia.accessapi.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.com.academia.accessapi.config.RelogioConfig;
import br.com.academia.accessapi.dto.AcessoItem;
import br.com.academia.accessapi.dto.AcessoRequest;
import br.com.academia.accessapi.dto.AcessoResposta;
import br.com.academia.accessapi.model.Acesso;
import br.com.academia.accessapi.model.enums.MotivoAcesso;
import br.com.academia.accessapi.model.enums.MotivoReconhecimento;
import br.com.academia.accessapi.model.enums.ResultadoAcesso;
import br.com.academia.accessapi.model.enums.SituacaoAluno;
import br.com.academia.accessapi.model.enums.SituacaoBiometria;
import br.com.academia.accessapi.repository.AcessoRepository;
import br.com.academia.accessapi.repository.AlunoRepository;
import br.com.academia.accessapi.repository.AlunoRepository.AlunoParaAcesso;
import br.com.academia.accessapi.repository.ConsentimentoRepository;

/** Regra de acesso, histórico e catraca simulada (CMP-12). */
@Service
public class AcessoService {

    static final int LIMITE_DO_DIA = 200;
    private static final Logger log = LoggerFactory.getLogger(AcessoService.class);

    private final AlunoRepository alunos;
    private final ConsentimentoRepository consentimentos;
    private final AcessoRepository acessos;
    private final CatracaSimulada catraca;
    private final Clock relogio;

    public AcessoService(AlunoRepository alunos, ConsentimentoRepository consentimentos, AcessoRepository acessos,
            CatracaSimulada catraca, Clock relogio) {
        this.alunos = alunos;
        this.consentimentos = consentimentos;
        this.acessos = acessos;
        this.catraca = catraca;
        this.relogio = relogio;
    }

    @Transactional
    public AcessoResposta registrar(AcessoRequest pedido) {
        AlunoParaAcesso aluno = pedido.motivo() == MotivoReconhecimento.OK
            ? alunos.findParaAcessoById(pedido.alunoId()).orElse(null)
            : null;
        MotivoAcesso motivo = decidir(pedido.motivo(), aluno);
        var resultado = motivo == MotivoAcesso.OK ? ResultadoAcesso.LIBERADO : ResultadoAcesso.NEGADO;
        acessos.save(new Acesso(pedido.alunoId(), resultado, motivo, pedido.semelhanca(), pedido.vivacidade(),
            OffsetDateTime.now(relogio)));
        // PJ-04: só id, resultado, motivo e os números
        log.info("passagem resultado={} motivo={} aluno_id={} semelhanca={} vivacidade={}", resultado, motivo,
            pedido.alunoId(), pedido.semelhanca(), pedido.vivacidade());
        if (resultado == ResultadoAcesso.LIBERADO) {
            catraca.abrir(pedido.alunoId());
        }
        return new AcessoResposta(resultado.name(), motivo.name(), primeiroNome(aluno));
    }

    /** A ordem é a do CMP-12. */
    private MotivoAcesso decidir(MotivoReconhecimento reconhecimento, AlunoParaAcesso aluno) {
        if (reconhecimento != MotivoReconhecimento.OK) {
            return MotivoAcesso.valueOf(reconhecimento.name());
        }
        if (aluno == null) {
            return MotivoAcesso.DESCONHECIDO;
        }
        if (aluno.getSituacao() == SituacaoAluno.EXCLUIDO) {
            return MotivoAcesso.EXCLUIDO;
        }
        boolean consentimentoVigente = consentimentos.findTopByAlunoIdOrderByAceitoEmDesc(aluno.getId())
            .map(c -> c.vigente()).orElse(false);
        if (!consentimentoVigente) {
            return MotivoAcesso.SEM_CONSENTIMENTO;
        }
        if (aluno.getBiometria() != SituacaoBiometria.CADASTRADA) {
            return MotivoAcesso.SEM_BIOMETRIA;
        }
        return switch (aluno.getSituacao()) {
            case INATIVO -> MotivoAcesso.INATIVO;
            case INADIMPLENTE -> MotivoAcesso.INADIMPLENTE;
            default -> MotivoAcesso.OK;
        };
    }

    /** Passagens do dia (America/Sao_Paulo, JS-11), mais recentes primeiro, até 200. */
    @Transactional(readOnly = true)
    public List<AcessoItem> listar(LocalDate data, UUID alunoId) {
        LocalDate dia = data != null ? data : LocalDate.now(relogio);
        OffsetDateTime inicio = dia.atStartOfDay(RelogioConfig.FUSO).toOffsetDateTime();
        OffsetDateTime fim = dia.plusDays(1).atStartOfDay(RelogioConfig.FUSO).toOffsetDateTime();
        List<Acesso> lista = alunoId == null
            ? acessos.findByOcorridoEmGreaterThanEqualAndOcorridoEmLessThanOrderByOcorridoEmDesc(inicio, fim,
                Limit.of(LIMITE_DO_DIA))
            : acessos.findByAlunoIdAndOcorridoEmGreaterThanEqualAndOcorridoEmLessThanOrderByOcorridoEmDesc(alunoId,
                inicio, fim, Limit.of(LIMITE_DO_DIA));
        var ids = lista.stream().map(Acesso::getAlunoId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<UUID, AlunoParaAcesso> nomes = ids.isEmpty() ? Map.of()
            : alunos.findParaAcessoByIdIn(ids).stream().collect(Collectors.toMap(AlunoParaAcesso::getId, Function.identity()));
        return lista.stream()
            .map(a -> new AcessoItem(a.getId(), a.getAlunoId(), primeiroNome(nomes.get(a.getAlunoId())),
                a.getResultado().name(), a.getMotivo().name(), a.getSemelhanca(), a.getVivacidade(), a.getOcorridoEm()))
            .toList();
    }

    /** Aluno excluído não tem mais nome (PJ-05). */
    static String primeiroNome(AlunoParaAcesso aluno) {
        if (aluno == null || aluno.getSituacao() == SituacaoAluno.EXCLUIDO || aluno.getNome() == null) {
            return null;
        }
        return aluno.getNome().strip().split("\\s+")[0];
    }
}
