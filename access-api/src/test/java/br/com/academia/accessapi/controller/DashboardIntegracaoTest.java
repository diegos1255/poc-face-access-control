package br.com.academia.accessapi.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import br.com.academia.accessapi.IntegracaoBase;
import br.com.academia.accessapi.Navegador;
import br.com.academia.accessapi.Navegador.Resposta;
import br.com.academia.accessapi.config.RelogioConfig;
import tools.jackson.databind.JsonNode;

/**
 * REQ-19: só contagens, sem dado pessoal, com "hoje" e os 7 dias em America/Sao_Paulo. O relógio é fixo em
 * 2026-12-21 23:30 de São Paulo (já 22/12 em UTC): o recorte pelo fuso errado aparece em qualquer hora da suíte.
 */
class DashboardIntegracaoTest extends IntegracaoBase {

    static final Instant HOJE_23_30 = Instant.parse("2026-12-22T02:30:00Z");

    /** Relógio da aplicação neste teste: parado e ajustável. */
    static class RelogioDeTeste extends Clock {
        volatile Instant agora = HOJE_23_30;

        @Override
        public ZoneId getZone() {
            return RelogioConfig.FUSO;
        }

        @Override
        public Clock withZone(ZoneId zona) {
            return Clock.fixed(agora, zona);
        }

        @Override
        public Instant instant() {
            return agora;
        }
    }

    @TestConfiguration
    static class Relogio {
        @Bean
        @Primary
        RelogioDeTeste relogioDeTeste() {
            return new RelogioDeTeste();
        }
    }

    @Autowired
    RelogioDeTeste relogio;

    Navegador admin;
    Navegador recepcao;
    UUID criador;
    LocalDate hoje;

    @BeforeEach
    void entrar() {
        relogio.agora = HOJE_23_30;
        hoje = LocalDate.parse("2026-12-21");
        admin = navegador();
        admin.get("/api/auth/estado");
        admin.post("/api/auth/primeiro-acesso", Map.of("nome", "Diego", "email", "diego@academia.local",
            "senha", "Senha12345"));
        admin.post("/api/auth/login", Map.of("email", "diego@academia.local", "senha", "Senha12345"));
        admin.post("/api/usuarios", Map.of("nome", "Ana Recepção", "email", "ana@academia.local",
            "senha", "Recepcao123", "perfilId", Perfis.id(admin, "RECEPCAO")));
        recepcao = navegador();
        recepcao.get("/api/auth/estado");
        recepcao.post("/api/auth/login", Map.of("email", "ana@academia.local", "senha", "Recepcao123"));
        criador = jdbc.queryForObject("SELECT id FROM usuario_painel WHERE email = 'diego@academia.local'", UUID.class);
    }

    UUID aluno(String nome, String situacao, String biometria) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO aluno (id, nome, cpf_hash, situacao, biometria, criado_por, created_date, updated_date) "
            + "VALUES (?, ?, ?, ?, ?, ?, now(), now())", id, nome, "hash-" + id, situacao, biometria, criador);
        return id;
    }

    void acesso(UUID alunoId, String resultado, String motivo, OffsetDateTime quando) {
        jdbc.update("INSERT INTO acesso (id, aluno_id, resultado, motivo, ocorrido_em) VALUES (?, ?, ?, ?, ?)",
            UUID.randomUUID(), alunoId, resultado, motivo, quando);
    }

    OffsetDateTime em(LocalDate dia, LocalTime hora) {
        return dia.atTime(hora).atZone(RelogioConfig.FUSO).toOffsetDateTime();
    }

    @Test
    void contaAlunosPorSituacaoEBiometriaSemOsExcluidos() {
        aluno("Ana Ativa", "ATIVO", "CADASTRADA");
        aluno("Bia Ativa", "ATIVO", "CADASTRADA");
        aluno("Caio Ativo", "ATIVO", "PENDENTE");
        aluno("Duda Devendo", "INADIMPLENTE", "PENDENTE");
        aluno("Edu Inativo", "INATIVO", "PENDENTE");
        aluno("Aluno excluído", "EXCLUIDO", "PENDENTE");
        aluno("Aluno excluído", "EXCLUIDO", "CADASTRADA");

        Resposta resposta = admin.get("/api/dashboard");

        assertThat(resposta.status()).isEqualTo(200);
        assertThat(resposta.corpo().get("alunosPorSituacao").toString())
            .isEqualTo("{\"ATIVO\":3,\"INADIMPLENTE\":1,\"INATIVO\":1}");
        assertThat(resposta.corpo().get("biometria").toString()).isEqualTo("{\"CADASTRADA\":2,\"PENDENTE\":3}");
    }

    @Test
    void bancoVazioDevolveZerosESeteDias() {
        JsonNode corpo = admin.get("/api/dashboard").corpo();

        assertThat(corpo.get("alunosPorSituacao").toString()).isEqualTo("{\"ATIVO\":0,\"INADIMPLENTE\":0,\"INATIVO\":0}");
        assertThat(corpo.get("biometria").toString()).isEqualTo("{\"CADASTRADA\":0,\"PENDENTE\":0}");
        assertThat(corpo.get("acessosHoje").toString()).isEqualTo("{\"liberados\":0,\"negados\":0}");
        assertThat(corpo.get("negadosHojePorMotivo").toString()).isEqualTo("[]");
        List<JsonNode> dias = corpo.get("acessosUltimos7Dias").valueStream().toList();
        assertThat(dias).hasSize(7);
        assertThat(dias.getFirst().toString())
            .isEqualTo("{\"data\":\"" + hoje.minusDays(6) + "\",\"liberados\":0,\"negados\":0}");
        assertThat(dias.getLast().get("data").asString()).isEqualTo(hoje.toString());
    }

    @Test
    void hojeEOsSeteDiasSaoRecortadosNoHorarioDeSaoPaulo() {
        acesso(null, "LIBERADO", "OK", em(hoje, LocalTime.MIDNIGHT));
        acesso(null, "LIBERADO", "OK", em(hoje, LocalTime.of(23, 59, 59, 999_000_000)));
        acesso(null, "LIBERADO", "OK", em(LocalDate.parse("2026-12-20"), LocalTime.of(23, 59, 59)));
        acesso(null, "LIBERADO", "OK", em(LocalDate.parse("2026-12-15"), LocalTime.MIDNIGHT));
        acesso(null, "LIBERADO", "OK", em(LocalDate.parse("2026-12-14"), LocalTime.of(23, 59, 59)));
        acesso(null, "LIBERADO", "OK", em(LocalDate.parse("2026-12-14"), LocalTime.NOON));

        JsonNode corpo = admin.get("/api/dashboard").corpo();

        assertThat(corpo.get("acessosHoje").get("liberados").asInt()).isEqualTo(2);
        List<JsonNode> dias = corpo.get("acessosUltimos7Dias").valueStream().toList();
        assertThat(dias.getFirst().toString()).isEqualTo("{\"data\":\"2026-12-15\",\"liberados\":1,\"negados\":0}");
        assertThat(dias.get(5).toString()).isEqualTo("{\"data\":\"2026-12-20\",\"liberados\":1,\"negados\":0}");
        assertThat(dias.getLast().toString()).isEqualTo("{\"data\":\"2026-12-21\",\"liberados\":2,\"negados\":0}");
        assertThat(dias.stream().mapToInt(d -> d.get("liberados").asInt()).sum()).isEqualTo(4);
    }

    @Test
    void aJanelaDeSeteDiasAtravessaAViradaDoAno() {
        relogio.agora = Instant.parse("2027-01-02T15:00:00Z"); // a sessão de 21/12 venceu: entra de novo
        admin = navegador();
        admin.get("/api/auth/estado");
        admin.post("/api/auth/login", Map.of("email", "diego@academia.local", "senha", "Senha12345"));
        acesso(null, "NEGADO", "DESCONHECIDO", em(LocalDate.parse("2026-12-27"), LocalTime.NOON));
        acesso(null, "LIBERADO", "OK", em(LocalDate.parse("2027-01-01"), LocalTime.NOON));

        List<JsonNode> dias = admin.get("/api/dashboard").corpo().get("acessosUltimos7Dias").valueStream().toList();

        assertThat(dias.stream().map(d -> d.get("data").asString())).containsExactly("2026-12-27", "2026-12-28",
            "2026-12-29", "2026-12-30", "2026-12-31", "2027-01-01", "2027-01-02");
        assertThat(dias.getFirst().get("negados").asInt()).isEqualTo(1);
        assertThat(dias.get(5).get("liberados").asInt()).isEqualTo(1);
    }

    @Test
    void negadosDeHojePorMotivoEmOrdemDecrescenteEEmpatePorMotivo() {
        for (int i = 0; i < 3; i++) {
            acesso(null, "NEGADO", "DESCONHECIDO", em(hoje, LocalTime.of(0, 30 + i)));
        }
        acesso(aluno("Duda Devendo", "INADIMPLENTE", "CADASTRADA"), "NEGADO", "INADIMPLENTE", em(hoje, LocalTime.of(1, 0)));
        acesso(null, "NEGADO", "FRAUDE", em(hoje, LocalTime.of(1, 5)));
        acesso(null, "NEGADO", "FRAUDE", em(hoje.minusDays(1), LocalTime.NOON)); // ontem não entra nos motivos de hoje

        JsonNode corpo = admin.get("/api/dashboard").corpo();

        assertThat(corpo.get("negadosHojePorMotivo").toString()).isEqualTo(
            "[{\"motivo\":\"DESCONHECIDO\",\"quantidade\":3},{\"motivo\":\"FRAUDE\",\"quantidade\":1},"
                + "{\"motivo\":\"INADIMPLENTE\",\"quantidade\":1}]");
        assertThat(corpo.get("acessosHoje").get("negados").asInt()).isEqualTo(5);
        assertThat(corpo.get("acessosUltimos7Dias").get(5).get("negados").asInt()).isEqualTo(1);
    }

    @Test
    void motivosSaemPelaQuantidadeMesmoContraAOrdemAlfabetica() {
        for (int i = 0; i < 3; i++) {
            acesso(null, "NEGADO", "SEM_BIOMETRIA", em(hoje, LocalTime.of(2, i)));
        }
        acesso(null, "NEGADO", "INATIVO", em(hoje, LocalTime.of(3, 0)));
        acesso(null, "NEGADO", "INATIVO", em(hoje, LocalTime.of(3, 1)));
        acesso(null, "NEGADO", "FRAUDE", em(hoje, LocalTime.of(4, 0)));
        acesso(null, "NEGADO", "DESCONHECIDO", em(hoje, LocalTime.of(4, 1)));

        assertThat(admin.get("/api/dashboard").corpo().get("negadosHojePorMotivo").toString()).isEqualTo(
            "[{\"motivo\":\"SEM_BIOMETRIA\",\"quantidade\":3},{\"motivo\":\"INATIVO\",\"quantidade\":2},"
                + "{\"motivo\":\"DESCONHECIDO\",\"quantidade\":1},{\"motivo\":\"FRAUDE\",\"quantidade\":1}]");
    }

    @Test
    void passagemDeAlunoExcluidoContaNosAcessosMasOAlunoNao() {
        UUID excluido = aluno("Aluno excluído", "EXCLUIDO", "PENDENTE");
        acesso(excluido, "LIBERADO", "OK", em(hoje, LocalTime.of(0, 1)));

        JsonNode corpo = admin.get("/api/dashboard").corpo();

        assertThat(corpo.get("acessosHoje").get("liberados").asInt()).isEqualTo(1);
        assertThat(corpo.get("alunosPorSituacao").toString()).isEqualTo("{\"ATIVO\":0,\"INADIMPLENTE\":0,\"INATIVO\":0}");
    }

    @Test
    void respostaNaoTemNomeNemIdDeAluno() {
        UUID maria = aluno("Maria Souza", "ATIVO", "CADASTRADA");
        acesso(maria, "LIBERADO", "OK", em(hoje, LocalTime.of(0, 1)));
        acesso(maria, "NEGADO", "INADIMPLENTE", em(hoje, LocalTime.of(0, 2)));

        JsonNode resposta = admin.get("/api/dashboard").corpo();

        assertThat(resposta.toString()).doesNotContain("Maria").doesNotContain(maria.toString()).doesNotContain("hash-");
        // formato fechado: um campo novo (de aluno ou não) derruba o teste
        assertThat(campos(resposta)).containsExactly("alunosPorSituacao", "biometria", "acessosHoje",
            "negadosHojePorMotivo", "acessosUltimos7Dias");
        assertThat(campos(resposta.get("acessosHoje"))).containsExactly("liberados", "negados");
        assertThat(campos(resposta.get("acessosUltimos7Dias").get(0))).containsExactly("data", "liberados", "negados");
        assertThat(campos(resposta.get("negadosHojePorMotivo").get(0))).containsExactly("motivo", "quantidade");
    }

    static List<String> campos(JsonNode no) {
        if (no == null) {
            return List.of();
        }
        List<String> nomes = new ArrayList<>();
        Iterator<String> it = no.propertyNames().iterator();
        it.forEachRemaining(nomes::add);
        return nomes;
    }

    @Test
    void recepcaoVeODashboardEPerdeAoTirarOMenu() {
        assertThat(recepcao.get("/api/dashboard").status()).isEqualTo(200);

        jdbc.update("DELETE FROM perfil_menu WHERE perfil_id = (SELECT id FROM perfil WHERE codigo = 'RECEPCAO') "
            + "AND menu_id = (SELECT id FROM menu WHERE codigo = 'DASHBOARD')");

        Resposta negado = recepcao.get("/api/dashboard");
        assertThat(negado.status()).isEqualTo(403);
        assertThat(negado.corpo().get("code").asString()).isEqualTo("SEM_PERMISSAO");
    }

    @Test
    void semLoginDa401() {
        assertThat(navegador().get("/api/dashboard").status()).isEqualTo(401);
    }
}
