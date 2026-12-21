package br.com.academia.accessapi.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

import br.com.academia.accessapi.config.RelogioConfig;
import br.com.academia.accessapi.dto.AcessoRequest;
import br.com.academia.accessapi.dto.AcessoResposta;
import br.com.academia.accessapi.model.Acesso;
import br.com.academia.accessapi.model.Consentimento;
import br.com.academia.accessapi.model.enums.MotivoReconhecimento;
import br.com.academia.accessapi.model.enums.SituacaoAluno;
import br.com.academia.accessapi.model.enums.SituacaoBiometria;
import br.com.academia.accessapi.repository.AcessoRepository;
import br.com.academia.accessapi.repository.AlunoRepository;
import br.com.academia.accessapi.repository.AlunoRepository.AlunoParaAcesso;
import br.com.academia.accessapi.repository.ConsentimentoRepository;

/** REQ-12: a regra do CMP-12, na ordem da spec, com uma tabela de casos. */
class AcessoServiceTest {

    static final UUID MARIA = UUID.fromString("6b1f8f4e-2c1a-4a51-9d1e-0c9d5e7a1b23");
    static final Clock RELOGIO = Clock.fixed(Instant.parse("2026-12-20T13:00:00Z"), RelogioConfig.FUSO);

    AlunoRepository alunos = mock(AlunoRepository.class);
    ConsentimentoRepository consentimentos = mock(ConsentimentoRepository.class);
    AcessoRepository acessos = mock(AcessoRepository.class);
    CatracaSimulada catraca = mock(CatracaSimulada.class);
    AcessoService servico = new AcessoService(alunos, consentimentos, acessos, catraca, RELOGIO);

    @BeforeEach
    void gravarDevolveOProprio() {
        when(acessos.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    record Aluno(UUID id, String nome, SituacaoAluno situacao, SituacaoBiometria biometria) implements AlunoParaAcesso {
        @Override public UUID getId() { return id; }
        @Override public String getNome() { return nome; }
        @Override public SituacaoAluno getSituacao() { return situacao; }
        @Override public SituacaoBiometria getBiometria() { return biometria; }
    }

    void existeMaria(SituacaoAluno situacao, SituacaoBiometria biometria, String consentimento) {
        when(alunos.findParaAcessoById(MARIA)).thenReturn(Optional.of(new Aluno(MARIA, "Maria Souza", situacao, biometria)));
        Optional<Consentimento> c = switch (consentimento) {
            case "vigente" -> Optional.of(new Consentimento(MARIA, "2026-12-v1", OffsetDateTime.now(RELOGIO), UUID.randomUUID()));
            case "revogado" -> {
                var revogado = new Consentimento(MARIA, "2026-12-v1", OffsetDateTime.now(RELOGIO), UUID.randomUUID());
                revogado.setRevogadoEm(OffsetDateTime.now(RELOGIO));
                yield Optional.of(revogado);
            }
            default -> Optional.empty();
        };
        when(consentimentos.findTopByAlunoIdOrderByAceitoEmDesc(MARIA)).thenReturn(c);
    }

    static AcessoRequest ok() {
        return new AcessoRequest(MARIA, new BigDecimal("0.81"), new BigDecimal("0.97"), MotivoReconhecimento.OK);
    }

    @ParameterizedTest(name = "{0}/{1}/consentimento {2} → {3} {4}")
    @CsvSource({
        "ATIVO,        CADASTRADA, vigente,  LIBERADO, OK",
        "INADIMPLENTE, CADASTRADA, vigente,  NEGADO,   INADIMPLENTE",
        "INATIVO,      CADASTRADA, vigente,  NEGADO,   INATIVO",
        "EXCLUIDO,     CADASTRADA, revogado, NEGADO,   EXCLUIDO",
        "ATIVO,        CADASTRADA, revogado, NEGADO,   SEM_CONSENTIMENTO",
        "ATIVO,        CADASTRADA, nenhum,   NEGADO,   SEM_CONSENTIMENTO",
        "ATIVO,        PENDENTE,   vigente,  NEGADO,   SEM_BIOMETRIA",
        // a ordem conta: sem consentimento vem antes da biometria; biometria antes de inativo e inadimplente
        "INADIMPLENTE, PENDENTE,   revogado, NEGADO,   SEM_CONSENTIMENTO",
        "INATIVO,      PENDENTE,   vigente,  NEGADO,   SEM_BIOMETRIA",
    })
    void decideNaOrdemDoCmp12(SituacaoAluno situacao, SituacaoBiometria biometria, String consentimento,
            String resultado, String motivo) {
        existeMaria(situacao, biometria, consentimento);

        AcessoResposta resposta = servico.registrar(ok());

        assertThat(resposta.resultado()).isEqualTo(resultado);
        assertThat(resposta.motivo()).isEqualTo(motivo);
        verify(catraca, "LIBERADO".equals(resultado) ? org.mockito.Mockito.times(1) : never()).abrir(MARIA);
    }

    @org.junit.jupiter.api.Test
    void liberadoLevaSoOPrimeiroNomeEGravaAPassagemComOsValores() {
        existeMaria(SituacaoAluno.ATIVO, SituacaoBiometria.CADASTRADA, "vigente");

        AcessoResposta resposta = servico.registrar(ok());

        assertThat(resposta.primeiroNome()).isEqualTo("Maria");
        var gravado = ArgumentCaptor.forClass(Acesso.class);
        verify(acessos).save(gravado.capture());
        assertThat(gravado.getValue().getAlunoId()).isEqualTo(MARIA);
        assertThat(gravado.getValue().getSemelhanca()).isEqualByComparingTo("0.810");
        assertThat(gravado.getValue().getVivacidade()).isEqualByComparingTo("0.970");
        assertThat(gravado.getValue().getOcorridoEm()).isEqualTo(OffsetDateTime.now(RELOGIO));
    }

    @org.junit.jupiter.api.Test
    void excluidoNaoDevolveONome() {
        existeMaria(SituacaoAluno.EXCLUIDO, SituacaoBiometria.PENDENTE, "revogado");

        assertThat(servico.registrar(ok()).primeiroNome()).isNull();
    }

    @org.junit.jupiter.api.Test
    void fraudeNegaComOMesmoMotivoEGravaSemAluno() {
        AcessoResposta resposta = servico.registrar(
            new AcessoRequest(null, null, new BigDecimal("0.31"), MotivoReconhecimento.FRAUDE));

        assertThat(resposta.resultado()).isEqualTo("NEGADO");
        assertThat(resposta.motivo()).isEqualTo("FRAUDE");
        assertThat(resposta.primeiroNome()).isNull();
        var gravado = ArgumentCaptor.forClass(Acesso.class);
        verify(acessos).save(gravado.capture());
        assertThat(gravado.getValue().getAlunoId()).isNull();
        verify(alunos, never()).findParaAcessoById(any());
    }

    @org.junit.jupiter.api.Test
    void desconhecidoNegaComOMesmoMotivo() {
        AcessoResposta resposta = servico.registrar(
            new AcessoRequest(null, new BigDecimal("0.20"), new BigDecimal("0.95"), MotivoReconhecimento.DESCONHECIDO));

        assertThat(resposta.motivo()).isEqualTo("DESCONHECIDO");
    }

    @org.junit.jupiter.api.Test
    void alunoInexistenteViraDesconhecido() {
        when(alunos.findParaAcessoById(MARIA)).thenReturn(Optional.empty());

        AcessoResposta resposta = servico.registrar(ok());

        assertThat(resposta.resultado()).isEqualTo("NEGADO");
        assertThat(resposta.motivo()).isEqualTo("DESCONHECIDO");
    }
}
