package br.com.academia.accessapi.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

import br.com.academia.accessapi.FaceServiceFalso;
import br.com.academia.accessapi.IntegracaoBase;
import br.com.academia.accessapi.Navegador;
import br.com.academia.accessapi.service.PendenciaBiometriaJob;

/** REQ-13 e REQ-14 (parte F10): exclusão, revogação, novo consentimento e o job das pendências. */
@ExtendWith(OutputCaptureExtension.class)
@TestPropertySource(properties = "logging.level.org.springframework.web=DEBUG")
class ExclusaoIntegracaoTest extends IntegracaoBase {

    static final List<String> PROIBIDOS = List.of("Maria Souza", "52998224725", "529.982.247-25", "11987654321",
        "maria@exemplo.com", SERVICE_TOKEN);

    @Autowired
    PendenciaBiometriaJob job;

    Navegador recepcao;
    String maria;

    @BeforeEach
    void preparar() {
        recepcao = PreparoDeAluno.recepcaoLogada(this::navegador);
        maria = PreparoDeAluno.criarMariaComRosto(recepcao);
        FaceServiceFalso.PEDIDOS.clear();
    }

    Map<String, Object> linhaDaMaria() {
        return jdbc.queryForMap("SELECT nome, cpf_cifrado, telefone_cifrado, email_cifrado, cpf_hash, situacao "
            + "FROM aluno WHERE id = ?::uuid", maria);
    }

    String tipoDaPendencia() {
        var tipos = jdbc.queryForList("SELECT tipo FROM pendencia_biometria WHERE aluno_id = ?::uuid", String.class, maria);
        return tipos.isEmpty() ? null : tipos.get(0);
    }

    @Test
    void exclusaoComOFaceServiceNoArApagaTudoNaHora(CapturedOutput saida) {
        var resposta = recepcao.delete("/api/alunos/" + maria);

        assertThat(resposta.status()).isEqualTo(204);
        var linha = linhaDaMaria();
        assertThat(linha.get("nome")).isEqualTo("EXCLUÍDO");
        assertThat(linha.get("cpf_cifrado")).isNull();
        assertThat(linha.get("telefone_cifrado")).isNull();
        assertThat(linha.get("email_cifrado")).isNull();
        assertThat(linha.get("cpf_hash")).isEqualTo("excluido-" + maria);
        assertThat(linha.get("situacao")).isEqualTo("EXCLUIDO");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM consentimento WHERE aluno_id = ?::uuid "
            + "AND revogado_em IS NULL", Integer.class, maria)).isZero();
        assertThat(FaceServiceFalso.PEDIDOS).containsExactly("DELETE /rostos/" + maria);
        assertThat(tipoDaPendencia()).isNull();
        PROIBIDOS.forEach(p -> assertThat(saida.getOut()).doesNotContain(p));
    }

    @Test
    void exclusaoComOFaceServiceForaDa202EDeixaAPendencia() {
        FaceServiceFalso.exclusaoResponde(503);

        var resposta = recepcao.delete("/api/alunos/" + maria);

        assertThat(resposta.status()).isEqualTo(202);
        assertThat(resposta.corpo().get("exclusaoPendente").asBoolean()).isTrue();
        assertThat(linhaDaMaria().get("situacao")).isEqualTo("EXCLUIDO");
        assertThat(linhaDaMaria().get("cpf_cifrado")).isNull();
        assertThat(tipoDaPendencia()).isEqualTo("EXCLUSAO");
    }

    @Test
    void jobApagaOsVetoresQuandoOFaceServiceVolta() {
        FaceServiceFalso.exclusaoResponde(503);
        recepcao.delete("/api/alunos/" + maria);
        jdbc.update("UPDATE pendencia_biometria SET proxima_tentativa = now() - interval '1 minute'");
        FaceServiceFalso.exclusaoResponde(204);
        FaceServiceFalso.PEDIDOS.clear();

        job.executar();

        assertThat(FaceServiceFalso.PEDIDOS).containsExactly("DELETE /rostos/" + maria);
        assertThat(tipoDaPendencia()).isNull();
    }

    @Test
    void jobComOFaceServiceAindaForaSomaATentativaEAdiaUmMinuto() {
        FaceServiceFalso.exclusaoResponde(503);
        recepcao.delete("/api/alunos/" + maria);
        jdbc.update("UPDATE pendencia_biometria SET proxima_tentativa = now() - interval '1 minute'");

        job.executar();

        var pendencia = jdbc.queryForMap("SELECT tentativas, proxima_tentativa, ultimo_erro FROM pendencia_biometria");
        assertThat(pendencia.get("tentativas")).isEqualTo(1);
        var proxima = ((java.sql.Timestamp) pendencia.get("proxima_tentativa")).toInstant();
        assertThat(proxima).isBetween(java.time.Instant.now().plusSeconds(50), java.time.Instant.now().plusSeconds(70));
        assertThat(pendencia.get("ultimo_erro")).isNotNull();
    }

    @Test
    void jobChamaOFaceServiceSemTravarAPendenciaECadastroNoMeioVoltaParaPendente() {
        FaceServiceFalso.exclusaoResponde(503);
        recepcao.delete("/api/alunos/" + maria + "/consentimento");
        jdbc.update("UPDATE pendencia_biometria SET proxima_tentativa = now() - interval '1 minute'");
        FaceServiceFalso.exclusaoResponde(204);
        // enquanto o job apaga, um cadastro novo termina: tira a pendência (travaria se o job a segurasse)
        FaceServiceFalso.duranteAExclusao(() -> {
            jdbc.update("DELETE FROM pendencia_biometria WHERE aluno_id = ?::uuid", maria);
            jdbc.update("UPDATE aluno SET biometria = 'CADASTRADA' WHERE id = ?::uuid", maria);
        });

        job.executar();

        assertThat(jdbc.queryForObject("SELECT biometria FROM aluno WHERE id = ?::uuid", String.class, maria))
            .isEqualTo("PENDENTE");
    }

    @Test
    void cadastroQueTerminaDepoisDaRevogacaoEDescartado() {
        FaceServiceFalso.duranteOCadastro(() -> jdbc.update(
            "UPDATE consentimento SET revogado_em = now() WHERE aluno_id = ?::uuid", maria));
        FaceServiceFalso.PEDIDOS.clear();

        var resposta = recepcao.post("/api/alunos/" + maria + "/biometria?substituir=true");

        assertThat(resposta.status()).isEqualTo(409);
        assertThat(resposta.corpo().get("code").asString()).isEqualTo("CADASTRO_CANCELADO");
        assertThat(FaceServiceFalso.PEDIDOS).contains("DELETE /rostos/" + maria);
    }

    @Test
    void jobNaoQuebraSeOutraLimpezaResolveuAPendenciaDuranteODelete() {
        FaceServiceFalso.exclusaoResponde(503);
        recepcao.delete("/api/alunos/" + maria);
        String pedro = recepcao.post("/api/alunos", Map.of("nome", "Pedro Alves", "cpf", "123.456.789-09",
            "consentimentoBiometria", true, "versaoTermo", "2026-12-v1")).corpo().get("id").asString();
        recepcao.delete("/api/alunos/" + pedro);
        jdbc.update("UPDATE pendencia_biometria SET proxima_tentativa = now() - interval '1 minute'");
        String biometriaAntes = jdbc.queryForObject("SELECT biometria FROM aluno WHERE id = ?::uuid", String.class,
            maria);
        // o DELETE do job falha, mas no meio dele a limpeza de um cadastro tira a pendência da Maria
        FaceServiceFalso.duranteAExclusao(() ->
            jdbc.update("DELETE FROM pendencia_biometria WHERE aluno_id = ?::uuid", maria));
        FaceServiceFalso.PEDIDOS.clear();

        job.executar();

        assertThat(FaceServiceFalso.PEDIDOS).contains("DELETE /rostos/" + maria, "DELETE /rostos/" + pedro);
        assertThat(jdbc.queryForObject("SELECT tentativas FROM pendencia_biometria WHERE aluno_id = ?::uuid",
            Integer.class, pedro)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT biometria FROM aluno WHERE id = ?::uuid", String.class, maria))
            .isEqualTo(biometriaAntes);
    }

    @Test
    void jobNaoTentaAntesDaHora() {
        FaceServiceFalso.exclusaoResponde(503);
        recepcao.delete("/api/alunos/" + maria);
        jdbc.update("UPDATE pendencia_biometria SET proxima_tentativa = now() + interval '10 minutes'");
        FaceServiceFalso.PEDIDOS.clear();

        job.executar();

        assertThat(FaceServiceFalso.PEDIDOS).isEmpty();
    }

    @Test
    void jobApagaTentativasDeLoginComMaisDe24Horas() {
        jdbc.update("INSERT INTO tentativa_login (email, ocorrida_em, sucesso) VALUES ('x@y.z', ?, false), ('x@y.z', ?, false)",
            OffsetDateTime.now(ZoneOffset.UTC).minusHours(25), OffsetDateTime.now(ZoneOffset.UTC).minusHours(1));
        long antes = jdbc.queryForObject("SELECT count(*) FROM tentativa_login", Long.class);

        job.executar();

        assertThat(jdbc.queryForObject("SELECT count(*) FROM tentativa_login", Long.class)).isEqualTo(antes - 1);
    }

    @Test
    void excluidaPassandoNaCatracaENegadaComoExcluida() throws Exception {
        FaceServiceFalso.exclusaoResponde(503);
        recepcao.delete("/api/alunos/" + maria);

        var resposta = mvc.perform(post("/api/acessos").contentType(MediaType.APPLICATION_JSON)
            .header("X-Service-Token", SERVICE_TOKEN)
            .content("{\"alunoId\":\"" + maria + "\",\"semelhanca\":0.8,\"vivacidade\":0.9,\"motivo\":\"OK\"}"))
            .andReturn().getResponse();

        assertThat(json.readTree(resposta.getContentAsString()).get("motivo").asString()).isEqualTo("EXCLUIDO");
    }

    @Test
    void mesmoCpfPodeSerCadastradoDeNovoDepoisDaExclusao() {
        recepcao.delete("/api/alunos/" + maria);

        assertThat(recepcao.post("/api/alunos", PreparoDeAluno.MARIA).status()).isEqualTo(201);
    }

    @Test
    void excluirDeNovoE204() {
        recepcao.delete("/api/alunos/" + maria);

        assertThat(recepcao.delete("/api/alunos/" + maria).status()).isEqualTo(204);
    }

    @Test
    void historicoFicaSoComOIdEODetalheSemCpf() throws Exception {
        mvc.perform(post("/api/acessos").contentType(MediaType.APPLICATION_JSON).header("X-Service-Token", SERVICE_TOKEN)
            .content("{\"alunoId\":\"" + maria + "\",\"semelhanca\":0.8,\"vivacidade\":0.9,\"motivo\":\"OK\"}"));

        recepcao.delete("/api/alunos/" + maria);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM acesso WHERE aluno_id = ?::uuid", Integer.class, maria))
            .isEqualTo(1);
        var detalhe = recepcao.get("/api/alunos/" + maria).corpo();
        assertThat(detalhe.get("cpfMascarado").isNull()).isTrue();
        assertThat(recepcao.get("/api/acessos").corpo().get(0).get("primeiroNome").isNull()).isTrue();
    }

    @Test
    void alunoInexistenteDa404() {
        assertThat(recepcao.delete("/api/alunos/" + java.util.UUID.randomUUID()).status()).isEqualTo(404);
    }

    @Test
    void revogacaoApagaOsVetoresEBloqueiaONovoCadastro(CapturedOutput saida) {
        var resposta = recepcao.delete("/api/alunos/" + maria + "/consentimento");

        assertThat(resposta.status()).isEqualTo(204);
        assertThat(jdbc.queryForObject("SELECT biometria FROM aluno WHERE id = ?::uuid", String.class, maria))
            .isEqualTo("PENDENTE");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM consentimento WHERE aluno_id = ?::uuid "
            + "AND revogado_em IS NOT NULL", Integer.class, maria)).isEqualTo(1);
        assertThat(FaceServiceFalso.PEDIDOS).containsExactly("DELETE /rostos/" + maria);
        var cadastro = recepcao.post("/api/alunos/" + maria + "/biometria");
        assertThat(cadastro.status()).isEqualTo(422);
        assertThat(cadastro.corpo().get("code").asString()).isEqualTo("SEM_CONSENTIMENTO");
        PROIBIDOS.forEach(p -> assertThat(saida.getOut()).doesNotContain(p));
    }

    @Test
    void revogacaoComOFaceServiceForaDeixaPendenciaQueViraExclusao() {
        FaceServiceFalso.exclusaoResponde(503);

        assertThat(recepcao.delete("/api/alunos/" + maria + "/consentimento").status()).isEqualTo(204);
        assertThat(tipoDaPendencia()).isEqualTo("REVOGACAO");

        recepcao.delete("/api/alunos/" + maria);

        assertThat(tipoDaPendencia()).isEqualTo("EXCLUSAO");
    }

    @Test
    void novoConsentimentoDepoisDaRevogacaoVoltaAAceitarOCadastro() {
        recepcao.delete("/api/alunos/" + maria + "/consentimento");

        var novo = recepcao.post("/api/alunos/" + maria + "/consentimento", Map.of("versaoTermo", "2026-12-v1"));

        assertThat(novo.status()).isEqualTo(201);
        assertThat(novo.corpo().get("vigente").asBoolean()).isTrue();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM consentimento WHERE aluno_id = ?::uuid", Integer.class,
            maria)).isEqualTo(2);
        assertThat(recepcao.post("/api/alunos/" + maria + "/biometria").status()).isEqualTo(201);
    }

    @Test
    void novoConsentimentoComUmVigenteDa409() {
        var novo = recepcao.post("/api/alunos/" + maria + "/consentimento", Map.of("versaoTermo", "2026-12-v1"));

        assertThat(novo.status()).isEqualTo(409);
        assertThat(novo.corpo().get("code").asString()).isEqualTo("CONSENTIMENTO_JA_VIGENTE");
    }

    @Test
    void novoConsentimentoComOutraVersaoDa422() {
        recepcao.delete("/api/alunos/" + maria + "/consentimento");

        var novo = recepcao.post("/api/alunos/" + maria + "/consentimento", Map.of("versaoTermo", "2025-01-v1"));

        assertThat(novo.status()).isEqualTo(422);
        assertThat(novo.corpo().get("code").asString()).isEqualTo("TERMO_DESATUALIZADO");
    }

    @Test
    void alunoExcluidoNaoRevogaNemConsenteDeNovo() {
        recepcao.delete("/api/alunos/" + maria);

        assertThat(recepcao.delete("/api/alunos/" + maria + "/consentimento").status()).isEqualTo(422);
        assertThat(recepcao.post("/api/alunos/" + maria + "/consentimento", Map.of("versaoTermo", "2026-12-v1"))
            .status()).isEqualTo(422);
    }
}
