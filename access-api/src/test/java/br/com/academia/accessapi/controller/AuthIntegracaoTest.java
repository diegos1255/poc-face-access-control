package br.com.academia.accessapi.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;

import br.com.academia.accessapi.IntegracaoBase;
import br.com.academia.accessapi.Navegador;
import br.com.academia.accessapi.Navegador.Resposta;

/** REQ-08: primeiro acesso, login, cookie, CSRF, logout, limite de tentativas e papéis (Testcontainers). */
class AuthIntegracaoTest extends IntegracaoBase {

    static final Map<String, Object> DIEGO = Map.of("nome", "Diego", "email", "Diego@Academia.local",
        "senha", "Senha12345");

    Navegador abrirPainel() {
        var navegador = navegador();
        navegador.get("/api/auth/estado");
        return navegador;
    }

    Navegador adminLogado() {
        var navegador = abrirPainel();
        assertThat(navegador.post("/api/auth/primeiro-acesso", DIEGO).status()).isEqualTo(201);
        assertThat(navegador.post("/api/auth/login", Map.of("email", "diego@academia.local", "senha", "Senha12345"))
            .status()).isEqualTo(200);
        return navegador;
    }

    Navegador logadoComo(String email, String senha) {
        var navegador = abrirPainel();
        assertThat(navegador.post("/api/auth/login", Map.of("email", email, "senha", senha)).status()).isEqualTo(200);
        return navegador;
    }

    @Test
    void primeiroAcessoCriaOAdminComEmailEmMinusculasESenhaBcrypt() {
        var navegador = navegador();
        Resposta estado = navegador.get("/api/auth/estado");
        assertThat(estado.corpo().get("primeiroAcesso").asBoolean()).isTrue();
        assertThat(estado.corpo().get("usuario").isNull()).isTrue();
        assertThat(navegador.cookie("XSRF-TOKEN")).isNotBlank();

        Resposta criado = navegador.post("/api/auth/primeiro-acesso", DIEGO);

        assertThat(criado.status()).isEqualTo(201);
        assertThat(criado.corpo().get("perfil").get("codigo").asString()).isEqualTo("ADMIN");
        var linha = jdbc.queryForMap("SELECT u.email, u.senha_hash, p.codigo AS perfil FROM usuario_painel u "
            + "JOIN perfil p ON p.id = u.perfil_id");
        assertThat(linha.get("email")).isEqualTo("diego@academia.local");
        assertThat((String) linha.get("senha_hash")).startsWith("$2");
        assertThat(linha.get("perfil")).isEqualTo("ADMIN");
        assertThat(navegador.get("/api/auth/estado").corpo().get("primeiroAcesso").asBoolean()).isFalse();
    }

    @Test
    void primeiroAcessoComUsuarioJaExistenteResponde404() {
        var navegador = adminLogado();

        assertThat(navegador.post("/api/auth/primeiro-acesso", DIEGO).status()).isEqualTo(404);
    }

    @Test
    void doisPrimeirosAcessosAoMesmoTempoUmCriaEOOutroRecebe404() throws Exception {
        var largada = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (String email : List.of("a@academia.local", "b@academia.local")) {
            var navegador = abrirPainel();
            Callable<Integer> pedido = () -> {
                largada.await();
                return navegador.post("/api/auth/primeiro-acesso",
                    Map.of("nome", "Pessoa", "email", email, "senha", "Senha12345")).status();
            };
            respostas.add(executor.submit(pedido));
        }
        largada.countDown();
        List<Integer> status = new ArrayList<>();
        for (var resposta : respostas) {
            status.add(resposta.get());
        }
        executor.shutdown();

        assertThat(status).containsExactlyInAnyOrder(201, 404);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM usuario_painel", Integer.class)).isEqualTo(1);
    }

    @Test
    void loginCertoGravaOCookieHttpOnlySameSiteStrictDe8Horas() {
        var navegador = abrirPainel();
        navegador.post("/api/auth/primeiro-acesso", DIEGO);

        Resposta login = navegador.post("/api/auth/login", Map.of("email", "DIEGO@academia.local", "senha", "Senha12345"));

        assertThat(login.status()).isEqualTo(200);
        String cookie = login.bruta().getHeaders("Set-Cookie").stream()
            .filter(c -> c.startsWith("ACAD_SESSAO=")).findFirst().orElseThrow();
        assertThat(cookie).contains("HttpOnly").contains("SameSite=Strict").contains("Max-Age=28800").contains("Path=/");
        assertThat(navegador.get("/api/auth/estado").corpo().get("usuario").get("nome").asString()).isEqualTo("Diego");
    }

    @Test
    void senhaErradaEEmailInexistenteTemAMesmaResposta401() {
        var navegador = abrirPainel();
        navegador.post("/api/auth/primeiro-acesso", DIEGO);

        Resposta senhaErrada = navegador.post("/api/auth/login",
            Map.of("email", "diego@academia.local", "senha", "Errada12345"));
        Resposta emailInexistente = navegador.post("/api/auth/login",
            Map.of("email", "ninguem@academia.local", "senha", "Senha12345"));

        assertThat(senhaErrada.status()).isEqualTo(401);
        assertThat(emailInexistente.status()).isEqualTo(401);
        assertThat(senhaErrada.corpo().get("code").asString()).isEqualTo("CREDENCIAIS_INVALIDAS");
        assertThat(senhaErrada.corpo().get("message")).isEqualTo(emailInexistente.corpo().get("message"));
    }

    @Test
    void cincoErrosComMaiusculasBloqueiamOEmailEmMinusculasSemGravarO429() {
        var navegador = abrirPainel();
        navegador.post("/api/auth/primeiro-acesso", DIEGO);
        for (int i = 0; i < 5; i++) {
            navegador.post("/api/auth/login", Map.of("email", "Diego@Academia.local", "senha", "Errada12345"));
        }

        Resposta bloqueado = navegador.post("/api/auth/login",
            Map.of("email", "diego@academia.local", "senha", "Senha12345"));

        assertThat(bloqueado.status()).isEqualTo(429);
        assertThat(bloqueado.corpo().get("code").asString()).isEqualTo("MUITAS_TENTATIVAS");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM tentativa_login", Integer.class)).isEqualTo(5);
    }

    @Test
    void dezErrosAoMesmoTempoGravamCincoEOsOutrosRecebem429() throws Exception {
        var navegador = abrirPainel();
        navegador.post("/api/auth/primeiro-acesso", DIEGO);
        var largada = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(10);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            var outro = abrirPainel();
            respostas.add(executor.submit(() -> {
                largada.await();
                return outro.post("/api/auth/login", Map.of("email", "diego@academia.local", "senha", "Errada12345"))
                    .status();
            }));
        }
        largada.countDown();
        List<Integer> status = new ArrayList<>();
        for (var resposta : respostas) {
            status.add(resposta.get());
        }
        executor.shutdown();

        assertThat(status).filteredOn(s -> s == 401).hasSize(5);
        assertThat(status).filteredOn(s -> s == 429).hasSize(5);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM tentativa_login", Integer.class)).isEqualTo(5);
    }

    @Test
    void loginComEmailLongoResponde400ESenhaAcimaDe72BytesResponde401() {
        var navegador = abrirPainel();
        navegador.post("/api/auth/primeiro-acesso", DIEGO);

        Resposta emailLongo = navegador.post("/api/auth/login",
            Map.of("email", "a".repeat(200) + "@x.com", "senha", "Senha12345"));
        Resposta senhaLonga = navegador.post("/api/auth/login",
            Map.of("email", "diego@academia.local", "senha", "Senha12345" + "x".repeat(70)));

        assertThat(emailLongo.status()).isEqualTo(400);
        assertThat(senhaLonga.status()).isEqualTo(401);
        assertThat(senhaLonga.corpo().get("code").asString()).isEqualTo("CREDENCIAIS_INVALIDAS");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM tentativa_login WHERE NOT sucesso", Integer.class))
            .isEqualTo(1);
    }

    @Test
    void logoutSemSessaoSoApagaOCookie() {
        var navegador = abrirPainel();
        navegador.usarCookie("ACAD_SESSAO", "token-vencido");

        Resposta resposta = navegador.post("/api/auth/logout");

        assertThat(resposta.status()).isEqualTo(204);
        assertThat(resposta.bruta().getHeaders("Set-Cookie")).anyMatch(c -> c.startsWith("ACAD_SESSAO=;")
            && c.contains("Max-Age=0"));
    }

    @Test
    void corpoComTipoErradoResponde415ENao500() {
        var navegador = adminLogado();

        Resposta resposta = navegador.postTexto("/api/alunos/busca", "cpf=52998224725");

        assertThat(resposta.status()).isEqualTo(415);
        assertThat(resposta.corpo().get("code").asString()).isEqualTo("TIPO_NAO_SUPORTADO");
    }

    @Test
    void doisAdminsSeDesativandoAoMesmoTempoSobraUmAtivo() throws Exception {
        var a = adminLogado();
        String idB = a.post("/api/usuarios", Map.of("nome", "Outro Admin", "email", "b@academia.local",
            "senha", "Senha12345", "perfilId", Perfis.id(a, "ADMIN"))).corpo().get("id").asString();
        String idA = a.get("/api/auth/estado").corpo().get("usuario").get("id").asString();
        var b = logadoComo("b@academia.local", "Senha12345");
        var largada = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        var r1 = executor.submit(() -> { largada.await(); return a.patch("/api/usuarios/" + idB, Map.of("ativo", false)).status(); });
        var r2 = executor.submit(() -> { largada.await(); return b.patch("/api/usuarios/" + idA, Map.of("ativo", false)).status(); });
        largada.countDown();
        List<Integer> status = List.of(r1.get(), r2.get());
        executor.shutdown();

        assertThat(status).contains(200);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM usuario_painel u JOIN perfil p ON p.id = u.perfil_id WHERE u.ativo AND p.codigo = 'ADMIN'",
            Integer.class)).isEqualTo(1);
    }

    @Test
    void comOCookieCsrfDoEstadoOLoginEOCadastroDeAlunoPassam() {
        var navegador = adminLogado();

        Resposta aluno = navegador.post("/api/alunos", Map.of("nome", "Maria Souza", "cpf", "529.982.247-25",
            "consentimentoBiometria", true, "versaoTermo", "2026-12-v1"));

        assertThat(aluno.status()).isEqualTo(201);
    }

    @Test
    void semOCabecalhoCsrfOCadastroDeAlunoResponde403() {
        var navegador = adminLogado().semCsrf();

        Resposta aluno = navegador.post("/api/alunos", Map.of("nome", "Maria Souza", "cpf", "529.982.247-25",
            "consentimentoBiometria", true, "versaoTermo", "2026-12-v1"));

        assertThat(aluno.status()).isEqualTo(403);
        assertThat(aluno.corpo().get("code").asString()).isEqualTo("CSRF_INVALIDO");
    }

    @Test
    void loginSemCsrfResponde403() {
        var navegador = abrirPainel().semCsrf();

        assertThat(navegador.post("/api/auth/login", Map.of("email", "x@x.com", "senha", "y")).status()).isEqualTo(403);
    }

    @Test
    void depoisDoLogoutOCookieAntigoDeixaDeValer() {
        var navegador = adminLogado();
        String cookieAntigo = navegador.cookie("ACAD_SESSAO");

        assertThat(navegador.post("/api/auth/logout").status()).isEqualTo(204);

        var outro = abrirPainel();
        outro.usarCookie("ACAD_SESSAO", cookieAntigo);
        assertThat(outro.get("/api/alunos").status()).isEqualTo(401);
    }

    @Test
    void semLoginAsRotasDoPainelRespondem401() {
        assertThat(navegador().get("/api/alunos").status()).isEqualTo(401);
        assertThat(navegador().get("/api/termo").status()).isEqualTo(401);
    }

    @Test
    void recepcaoNaoCriaUsuarioEAdminCria() {
        var admin = adminLogado();
        Resposta criado = admin.post("/api/usuarios", Map.of("nome", "Ana Recepção", "email", "ana@academia.local",
            "senha", "Recepcao123", "perfilId", Perfis.id(admin, "RECEPCAO")));
        assertThat(criado.status()).isEqualTo(201);
        var recepcao = logadoComo("ana@academia.local", "Recepcao123");

        Resposta negado = recepcao.post("/api/usuarios", Map.of("nome", "Outra Pessoa", "email", "outra@academia.local",
            "senha", "Recepcao123", "perfilId", Perfis.id(admin, "RECEPCAO")));

        assertThat(negado.status()).isEqualTo(403);
        assertThat(negado.corpo().get("code").asString()).isEqualTo("SEM_PERMISSAO");
        assertThat(recepcao.get("/api/usuarios").status()).isEqualTo(403);
    }

    @Test
    void usuarioDesativadoComSessaoAbertaRecebe401NoProximoPedido() {
        var admin = adminLogado();
        String id = admin.post("/api/usuarios", Map.of("nome", "Ana Recepção", "email", "ana@academia.local",
            "senha", "Recepcao123", "perfilId", Perfis.id(admin, "RECEPCAO"))).corpo().get("id").asString();
        var recepcao = logadoComo("ana@academia.local", "Recepcao123");
        assertThat(recepcao.get("/api/alunos").status()).isEqualTo(200);

        assertThat(admin.patch("/api/usuarios/" + id, Map.of("ativo", false)).status()).isEqualTo(200);

        assertThat(recepcao.get("/api/alunos").status()).isEqualTo(401);
        assertThat(abrirPainel().post("/api/auth/login", Map.of("email", "ana@academia.local", "senha", "Recepcao123"))
            .status()).isEqualTo(401);
    }

    @Test
    void adminNaoDesativaASiMesmo() {
        var admin = adminLogado();
        String meuId = admin.get("/api/auth/estado").corpo().get("usuario").get("id").asString();

        Resposta resposta = admin.patch("/api/usuarios/" + meuId, Map.of("ativo", false));

        assertThat(resposta.status()).isEqualTo(422);
        assertThat(resposta.corpo().get("code").asString()).isEqualTo("NAO_PODE_DESATIVAR_A_SI");
    }

    @Test
    void emailDeUsuarioRepetidoResponde409() {
        var admin = adminLogado();

        Resposta repetido = admin.post("/api/usuarios", Map.of("nome", "Outro Diego", "email", "DIEGO@academia.local",
            "senha", "Senha12345", "perfilId", Perfis.id(admin, "RECEPCAO")));

        assertThat(repetido.status()).isEqualTo(409);
        assertThat(repetido.corpo().get("code").asString()).isEqualTo("EMAIL_JA_CADASTRADO");
    }

    @Test
    void senhasFracasOuAcimaDe72BytesRespondem400SemErro500() {
        var admin = adminLogado();
        String acentuada = "á".repeat(36) + "1"; // 73 bytes em UTF-8

        for (String senha : List.of("curta1", "somenteletras", acentuada)) {
            Resposta resposta = admin.post("/api/usuarios", Map.of("nome", "Pessoa Teste", "email",
                "p" + senha.length() + "@academia.local", "senha", senha, "perfilId", Perfis.id(admin, "RECEPCAO")));
            assertThat(resposta.status()).as(senha).isEqualTo(400);
        }
        Resposta longa = abrirPainel().post("/api/auth/primeiro-acesso",
            Map.of("nome", "Pessoa", "email", "x@academia.local", "senha", acentuada));
        assertThat(longa.status()).isEqualTo(400);
        Resposta criada = admin.post("/api/usuarios", Map.of("nome", "Pessoa Teste", "email", "q@academia.local",
            "senha", acentuada, "perfilId", Perfis.id(admin, "RECEPCAO")));
        assertThat(criada.corpo().get("fieldErrors").get(0).get("message").asString())
            .isEqualTo("senha acima de 72 bytes");
    }
}
