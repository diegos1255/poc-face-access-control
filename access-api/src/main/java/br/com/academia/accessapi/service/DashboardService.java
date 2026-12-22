package br.com.academia.accessapi.service;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.summingLong;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import br.com.academia.accessapi.config.RelogioConfig;
import br.com.academia.accessapi.dto.DashboardResposta;
import br.com.academia.accessapi.dto.DashboardResposta.AcessosDoDia;
import br.com.academia.accessapi.dto.DashboardResposta.AcessosHoje;
import br.com.academia.accessapi.dto.DashboardResposta.NegadosPorMotivo;
import br.com.academia.accessapi.model.enums.MotivoAcesso;
import br.com.academia.accessapi.model.enums.ResultadoAcesso;
import br.com.academia.accessapi.model.enums.SituacaoAluno;
import br.com.academia.accessapi.model.enums.SituacaoBiometria;
import br.com.academia.accessapi.repository.AcessoRepository;
import br.com.academia.accessapi.repository.AcessoRepository.ContagemDoDia;
import br.com.academia.accessapi.repository.AlunoRepository;
import br.com.academia.accessapi.repository.AlunoRepository.Contagem;

/** Números do dashboard (REQ-19): alunos sem os excluídos; hoje e os 7 dias em America/Sao_Paulo (JS-11). */
@Service
public class DashboardService {

    private static final int DIAS = 7;
    private static final Predicate<ContagemDoDia> LIBERADO = c -> c.getResultado() == ResultadoAcesso.LIBERADO;
    private static final Predicate<ContagemDoDia> NEGADO = c -> c.getResultado() == ResultadoAcesso.NEGADO;

    private final AlunoRepository alunos;
    private final AcessoRepository acessos;
    private final Clock relogio;

    public DashboardService(AlunoRepository alunos, AcessoRepository acessos, Clock relogio) {
        this.alunos = alunos;
        this.acessos = acessos;
        this.relogio = relogio;
    }

    /** REPEATABLE_READ: as consultas veem o mesmo momento do banco, e os cartões batem com os gráficos. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public DashboardResposta montar() {
        LocalDate hoje = LocalDate.now(relogio);
        LocalDate primeiro = hoje.minusDays(DIAS - 1L);
        OffsetDateTime inicio = primeiro.atStartOfDay(RelogioConfig.FUSO).toOffsetDateTime();
        OffsetDateTime fim = hoje.plusDays(1).atStartOfDay(RelogioConfig.FUSO).toOffsetDateTime();
        Map<LocalDate, List<ContagemDoDia>> porDia = acessos.contarPorDia(inicio, fim, RelogioConfig.FUSO.getId())
            .stream().collect(groupingBy(ContagemDoDia::getDia));
        List<ContagemDoDia> deHoje = porDia.getOrDefault(hoje, List.of());
        List<Contagem> deAlunos = alunos.contarPorSituacaoEBiometriaExceto(SituacaoAluno.EXCLUIDO);
        return new DashboardResposta(porSituacao(deAlunos), porBiometria(deAlunos),
            new AcessosHoje(somar(deHoje, LIBERADO), somar(deHoje, NEGADO)),
            negadosPorMotivo(deHoje), seteDias(porDia, primeiro));
    }

    /** Todas as situações menos a excluída sempre aparecem, com 0 quando não há aluno. */
    private static Map<SituacaoAluno, Long> porSituacao(List<Contagem> contagens) {
        Map<SituacaoAluno, Long> mapa = new EnumMap<>(SituacaoAluno.class);
        Arrays.stream(SituacaoAluno.values()).filter(s -> s != SituacaoAluno.EXCLUIDO).forEach(s -> mapa.put(s, 0L));
        contagens.forEach(c -> mapa.merge(c.getSituacao(), c.getQuantidade(), Long::sum));
        return mapa;
    }

    /**
     * As duas biometrias sempre aparecem, com 0 quando não há aluno. A ordem é a do contrato (CADASTRADA primeiro, a
     * fatia principal da rosca), não a do enum.
     */
    private static Map<SituacaoBiometria, Long> porBiometria(List<Contagem> contagens) {
        Map<SituacaoBiometria, Long> mapa = new LinkedHashMap<>();
        Stream.of(SituacaoBiometria.CADASTRADA, SituacaoBiometria.PENDENTE).forEach(b -> mapa.put(b, 0L));
        contagens.forEach(c -> mapa.merge(c.getBiometria(), c.getQuantidade(), Long::sum));
        return mapa;
    }

    /** Só motivos com passagem, do maior para o menor; no empate, pelo código do motivo. */
    private static List<NegadosPorMotivo> negadosPorMotivo(List<ContagemDoDia> deHoje) {
        return deHoje.stream().filter(NEGADO)
            .collect(groupingBy(ContagemDoDia::getMotivo, () -> new EnumMap<>(MotivoAcesso.class),
                summingLong(ContagemDoDia::getQuantidade)))
            .entrySet().stream()
            .map(e -> new NegadosPorMotivo(e.getKey(), e.getValue()))
            .sorted(Comparator.comparingLong(NegadosPorMotivo::quantidade).reversed()
                .thenComparing(m -> m.motivo().name()))
            .toList();
    }

    /** Sempre os 7 dias, do mais antigo a hoje, com 0 nos dias sem passagem. */
    private static List<AcessosDoDia> seteDias(Map<LocalDate, List<ContagemDoDia>> porDia, LocalDate primeiro) {
        return Stream.iterate(primeiro, d -> d.plusDays(1)).limit(DIAS)
            .map(dia -> {
                List<ContagemDoDia> doDia = porDia.getOrDefault(dia, List.of());
                return new AcessosDoDia(dia, somar(doDia, LIBERADO), somar(doDia, NEGADO));
            })
            .toList();
    }

    private static long somar(List<ContagemDoDia> contagens, Predicate<ContagemDoDia> filtro) {
        return contagens.stream().filter(filtro).mapToLong(ContagemDoDia::getQuantidade).sum();
    }
}
