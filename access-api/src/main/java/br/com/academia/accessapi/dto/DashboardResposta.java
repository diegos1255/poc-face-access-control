package br.com.academia.accessapi.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import br.com.academia.accessapi.model.enums.MotivoAcesso;
import br.com.academia.accessapi.model.enums.SituacaoAluno;
import br.com.academia.accessapi.model.enums.SituacaoBiometria;

/** Só contagens: nenhum nome, CPF ou id de aluno (REQ-19, PJ-04). */
public record DashboardResposta(Map<SituacaoAluno, Long> alunosPorSituacao, Map<SituacaoBiometria, Long> biometria,
        AcessosHoje acessosHoje, List<NegadosPorMotivo> negadosHojePorMotivo, List<AcessosDoDia> acessosUltimos7Dias) {

    public record AcessosHoje(long liberados, long negados) {
    }

    public record NegadosPorMotivo(MotivoAcesso motivo, long quantidade) {
    }

    public record AcessosDoDia(LocalDate data, long liberados, long negados) {
    }
}
