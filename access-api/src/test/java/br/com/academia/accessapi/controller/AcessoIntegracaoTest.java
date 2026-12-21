package br.com.academia.accessapi.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.TestPropertySource;

import br.com.academia.accessapi.IntegracaoBase;
import br.com.academia.accessapi.Navegador;
import tools.jackson.databind.JsonNode;

/** REQ-12 e REQ-14 (parte F9): passagem pela access-api, histórico do dia e logs sem nome. */
@ExtendWith(OutputCaptureExtension.class)
@TestPropertySource(properties = "logging.level.org.springframework.web=DEBUG")
class AcessoIntegracaoTest extends IntegracaoBase {

    Navegador recepcao;
    String maria;

    @BeforeEach
    void preparar() {
        recepcao = PreparoDeAluno.recepcaoLogada(this::navegador);
        maria = PreparoDeAluno.criarMariaComRosto(recepcao);
    }

    MockHttpServletResponse passar(String corpo, String token) throws Exception {
        var pedido = post("/api/acessos").contentType(MediaType.APPLICATION_JSON).content(corpo);
        if (token != null) {
            pedido.header("X-Service-Token", token);
        }
        return mvc.perform(pedido).andReturn().getResponse();
    }

    JsonNode passarOk(String alunoId) throws Exception {
        var resposta = passar("{\"alunoId\":\"" + alunoId + "\",\"semelhanca\":0.81,\"vivacidade\":0.97,\"motivo\":\"OK\"}",
            SERVICE_TOKEN);
        assertThat(resposta.getStatus()).isEqualTo(200);
        return json.readTree(resposta.getContentAsString());
    }

    @Test
    void mariaAtivaPassaComOPrimeiroNomeGravaALinhaEAbreACatraca(CapturedOutput saida) throws Exception {
        JsonNode resposta = passarOk(maria);

        assertThat(resposta.get("resultado").asString()).isEqualTo("LIBERADO");
        assertThat(resposta.get("motivo").asString()).isEqualTo("OK");
        assertThat(resposta.get("primeiroNome").asString()).isEqualTo("Maria");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM acesso WHERE aluno_id = ?::uuid", Integer.class, maria))
            .isEqualTo(1);
        assertThat(saida.getOut()).contains("CATRACA ABRIR aluno=" + maria);
        // REQ-14 (F9): no log, só id, resultado, motivo, semelhança e tempo
        assertThat(saida.getOut()).doesNotContain("Maria Souza").doesNotContain("Maria ").doesNotContain(SERVICE_TOKEN);
    }

    @Test
    void inadimplenteENegadoSemAbrirACatraca(CapturedOutput saida) throws Exception {
        recepcao.patch("/api/alunos/" + maria + "/situacao", Map.of("situacao", "INADIMPLENTE"));

        JsonNode resposta = passarOk(maria);

        assertThat(resposta.get("resultado").asString()).isEqualTo("NEGADO");
        assertThat(resposta.get("motivo").asString()).isEqualTo("INADIMPLENTE");
        assertThat(saida.getOut()).doesNotContain("CATRACA ABRIR");
    }

    @Test
    void fraudeGravaLinhaSemAluno() throws Exception {
        var resposta = passar("{\"alunoId\":null,\"motivo\":\"FRAUDE\",\"vivacidade\":0.31}", SERVICE_TOKEN);

        assertThat(resposta.getStatus()).isEqualTo(200);
        assertThat(json.readTree(resposta.getContentAsString()).get("motivo").asString()).isEqualTo("FRAUDE");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM acesso WHERE aluno_id IS NULL AND motivo = 'FRAUDE'",
            Integer.class)).isEqualTo(1);
    }

    @Test
    void idInexistenteViraDesconhecido() throws Exception {
        JsonNode resposta = passarOk(UUID.randomUUID().toString());

        assertThat(resposta.get("motivo").asString()).isEqualTo("DESCONHECIDO");
    }

    @Test
    void entradasInvalidasDao400() throws Exception {
        assertThat(passar("{\"alunoId\":null,\"motivo\":\"OK\"}", SERVICE_TOKEN).getStatus()).isEqualTo(400);
        assertThat(passar("{\"motivo\":\"SEM_ROSTO\"}", SERVICE_TOKEN).getStatus()).isEqualTo(400);
        assertThat(passar("{\"alunoId\":\"abc\",\"motivo\":\"OK\"}", SERVICE_TOKEN).getStatus()).isEqualTo(400);
        assertThat(passar("{\"alunoId\":\"" + maria + "\",\"motivo\":\"FRAUDE\"}", SERVICE_TOKEN).getStatus())
            .isEqualTo(400);
        assertThat(passar("{\"alunoId\":\"" + maria + "\",\"motivo\":\"OK\",\"semelhanca\":1.2}", SERVICE_TOKEN)
            .getStatus()).isEqualTo(400);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM acesso", Integer.class)).isZero();
    }

    @Test
    void semTokenOuComTokenErradoDa401() throws Exception {
        String corpo = "{\"alunoId\":\"" + maria + "\",\"motivo\":\"OK\"}";

        var semToken = passar(corpo, null);
        var errado = passar(corpo, "outro-token");

        assertThat(semToken.getStatus()).isEqualTo(401);
        assertThat(json.readTree(semToken.getContentAsString()).get("code").asString()).isEqualTo("TOKEN_INVALIDO");
        assertThat(errado.getStatus()).isEqualTo(401);
    }

    @Test
    void usuarioDoPainelNaoRegistraPassagemSemOToken() {
        assertThat(recepcao.post("/api/acessos", Map.of("alunoId", maria, "motivo", "OK")).status()).isEqualTo(401);
    }

    @Test
    void historicoDoDiaRecortadoNoHorarioDeBrasilia() {
        UUID id = UUID.fromString(maria);
        gravar(id, OffsetDateTime.parse("2026-12-20T23:59:59-03:00"));
        gravar(id, OffsetDateTime.parse("2026-12-21T00:00:00-03:00"));

        JsonNode dia20 = recepcao.get("/api/acessos?data=2026-12-20").corpo();
        JsonNode dia21 = recepcao.get("/api/acessos?data=2026-12-21").corpo();

        assertThat(dia20).hasSize(1);
        assertThat(dia20.get(0).get("ocorridoEm").asString()).startsWith("2026-12-21T02:59:59");
        assertThat(dia20.get(0).get("primeiroNome").asString()).isEqualTo("Maria");
        assertThat(dia21).hasSize(1);
    }

    @Test
    void semDataVemAsDeHojeEmOrdemDecrescente() throws Exception {
        passarOk(maria);
        passar("{\"alunoId\":null,\"motivo\":\"FRAUDE\",\"vivacidade\":0.31}", SERVICE_TOKEN);

        JsonNode hoje = recepcao.get("/api/acessos").corpo();

        assertThat(hoje).hasSize(2);
        assertThat(hoje.get(0).get("motivo").asString()).isEqualTo("FRAUDE");
        assertThat(hoje.get(0).get("primeiroNome").isNull()).isTrue();
    }

    @Test
    void historicoPedeLogin() {
        assertThat(navegador().get("/api/acessos").status()).isEqualTo(401);
    }

    void gravar(UUID alunoId, OffsetDateTime quando) {
        jdbc.update("INSERT INTO acesso (id, aluno_id, resultado, motivo, semelhanca, vivacidade, ocorrido_em) "
            + "VALUES (?, ?, 'LIBERADO', 'OK', 0.810, 0.970, ?)", UUID.randomUUID(), alunoId, quando);
    }
}
