package br.com.academia.accessapi.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import br.com.academia.accessapi.IntegracaoBase;
import br.com.academia.accessapi.Navegador;
import br.com.academia.accessapi.Navegador.Resposta;
import br.com.academia.accessapi.exception.ApiException;
import br.com.academia.accessapi.security.UsuarioLogado;
import br.com.academia.accessapi.repository.UsuarioPainelRepository;
import br.com.academia.accessapi.service.UsuarioPainelService;

/** REQ-17: menus por perfil vindos do banco, conferidos a cada pedido. */
@ExtendWith(OutputCaptureExtension.class)
class MenuIntegracaoTest extends IntegracaoBase {

    Navegador admin;
    Navegador recepcao;

    @BeforeEach
    void entrar() {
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
    }

    List<String> codigos(Resposta menus) {
        return menus.corpo().valueStream().map(m -> m.get("codigo").asString()).toList();
    }

    void tirarMenu(String perfil, String menu) {
        jdbc.update("DELETE FROM perfil_menu WHERE perfil_id = (SELECT id FROM perfil WHERE codigo = ?) "
            + "AND menu_id = (SELECT id FROM menu WHERE codigo = ?)", perfil, menu);
    }

    void ligarMenu(String perfil, String menu) {
        jdbc.update("INSERT INTO perfil_menu (perfil_id, menu_id) SELECT p.id, m.id FROM perfil p, menu m "
            + "WHERE p.codigo = ? AND m.codigo = ?", perfil, menu);
    }

    @Test
    void recepcaoRecebeDashboardAlunosEAcessosNessaOrdem() {
        Resposta menus = recepcao.get("/api/menus");

        assertThat(menus.status()).isEqualTo(200);
        assertThat(menus.corpo().toString()).isEqualTo(
            "[{\"codigo\":\"DASHBOARD\",\"rotulo\":\"Dashboard\",\"rota\":\"/dashboard\"},"
                + "{\"codigo\":\"ALUNOS\",\"rotulo\":\"Alunos\",\"rota\":\"/alunos\"},"
                + "{\"codigo\":\"ACESSOS\",\"rotulo\":\"Acessos\",\"rota\":\"/acessos\"}]");
    }

    @Test
    void adminRecebeOsQuatroMenus() {
        assertThat(codigos(admin.get("/api/menus"))).containsExactly("DASHBOARD", "ALUNOS", "ACESSOS", "USUARIOS");
    }

    @Test
    void semLoginMenusDa401() {
        assertThat(navegador().get("/api/menus").status()).isEqualTo(401);
    }

    @Test
    void recepcaoNaoListaUsuariosEAoGanharOMenuPassaNoPedidoSeguinte() {
        Resposta negado = recepcao.get("/api/usuarios");
        assertThat(negado.status()).isEqualTo(403);
        assertThat(negado.corpo().get("code").asString()).isEqualTo("SEM_PERMISSAO");

        ligarMenu("RECEPCAO", "USUARIOS");

        assertThat(recepcao.get("/api/usuarios").status()).isEqualTo(200);
    }

    @Test
    void adminSemOMenuAlunosRecebe403NosAlunos() {
        tirarMenu("ADMIN", "ALUNOS");

        Resposta resposta = admin.get("/api/alunos");

        assertThat(resposta.status()).isEqualTo(403);
        assertThat(resposta.corpo().get("code").asString()).isEqualTo("SEM_PERMISSAO");
        assertThat(codigos(admin.get("/api/menus"))).containsExactly("DASHBOARD", "ACESSOS", "USUARIOS");
    }

    @Test
    void endpointSemMenuNemSemMenuERecusado() {
        Resposta resposta = admin.get("/api/teste/sem-menu");

        assertThat(resposta.status()).isEqualTo(403);
        assertThat(resposta.corpo().get("code").asString()).isEqualTo("SEM_PERMISSAO");
    }

    @Test
    void rotaInexistenteContinua404() {
        assertThat(admin.get("/api/xyz").status()).isEqualTo(404);
    }

    @Test
    void perfilSemAcessosNaoListaMasOFaceServiceContinuaRegistrando() throws Exception {
        tirarMenu("RECEPCAO", "ACESSOS");

        assertThat(recepcao.get("/api/acessos").status()).isEqualTo(403);
        var pedido = post("/api/acessos")
            .header("X-Service-Token", SERVICE_TOKEN).contentType("application/json")
            .content("{\"alunoId\":null,\"semelhanca\":0.1,\"vivacidade\":0.9,\"motivo\":\"DESCONHECIDO\"}");
        assertThat(mvc.perform(pedido).andReturn().getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void perfilSemNenhumMenuRecebeListaVazia() {
        jdbc.update("DELETE FROM perfil_menu WHERE perfil_id = (SELECT id FROM perfil WHERE codigo = 'RECEPCAO')");

        assertThat(recepcao.get("/api/menus").corpo().toString()).isEqualTo("[]");
    }

    @Test
    void menusComAMesmaOrdemSaemPeloCodigo() {
        // RELATORIOS empata com DASHBOARD (0) e AGENDA com USUARIOS (3): só o desempate por código os ordena
        jdbc.update("INSERT INTO menu (codigo, rotulo, rota, ordem) VALUES ('RELATORIOS', 'Relatórios', '/relatorios', 0)");
        jdbc.update("INSERT INTO menu (codigo, rotulo, rota, ordem) VALUES ('AGENDA', 'Agenda', '/agenda', 3)");
        ligarMenu("ADMIN", "RELATORIOS");
        ligarMenu("ADMIN", "AGENDA");

        assertThat(codigos(admin.get("/api/menus")))
            .containsExactly("DASHBOARD", "RELATORIOS", "ALUNOS", "ACESSOS", "AGENDA", "USUARIOS");
    }

    @Test
    void perfisListaOsDoisPerfisParaQuemTemUsuarios() {
        Resposta perfis = admin.get("/api/perfis");

        assertThat(perfis.status()).isEqualTo(200);
        assertThat(perfis.corpo().valueStream().map(p -> p.get("codigo").asString()).toList())
            .containsExactlyInAnyOrder("ADMIN", "RECEPCAO");
        assertThat(recepcao.get("/api/perfis").status()).isEqualTo(403);
    }

    @Test
    void estadoELoginTrazemOPerfilNoLugarDoPapel() {
        var usuario = recepcao.get("/api/auth/estado").corpo().get("usuario");

        assertThat(usuario.has("papel")).isFalse();
        assertThat(usuario.get("perfil").get("codigo").asString()).isEqualTo("RECEPCAO");
        assertThat(usuario.get("perfil").get("nome").asString()).isEqualTo("Recepção");
    }

    @Test
    void listaDeUsuariosTrazOPerfilCompleto() {
        var ana = admin.get("/api/usuarios").corpo().valueStream()
            .filter(u -> u.get("email").asString().equals("ana@academia.local")).findFirst().orElseThrow();

        assertThat(ana.get("perfil").get("codigo").asString()).isEqualTo("RECEPCAO");
        assertThat(ana.get("perfil").get("id").asString()).isEqualTo(Perfis.id(admin, "RECEPCAO"));
    }

    @Test
    void perfilInexistenteNoCadastroDeUsuarioDa400() {
        Resposta resposta = admin.post("/api/usuarios", Map.of("nome", "Outra Pessoa", "email", "o@academia.local",
            "senha", "Senha12345", "perfilId", "6b1f8f4e-2c1a-4a51-9d1e-0c9d5e7a1b23"));

        assertThat(resposta.status()).isEqualTo(400);
    }

    String idDe(String email) {
        return admin.get("/api/usuarios").corpo().valueStream().filter(u -> u.get("email").asString().equals(email))
            .findFirst().orElseThrow().get("id").asString();
    }

    @Test
    void comDoisComOMenuUsuariosDesativarUmDa200() {
        ligarMenu("RECEPCAO", "USUARIOS");

        assertThat(admin.patch("/api/usuarios/" + idDe("ana@academia.local"), Map.of("ativo", false)).status())
            .isEqualTo(200);
    }

    @Autowired
    UsuarioPainelService usuariosDoPainel;

    @Autowired
    UsuarioPainelRepository usuariosRepo;

    @Test
    void contagemDoUltimoComUsuariosSoVeAtivosComOMenuForaOInformado() {
        UUID diego = UUID.fromString(idDe("diego@academia.local"));
        UUID ana = UUID.fromString(idDe("ana@academia.local"));
        assertThat(usuariosRepo.contarAtivosComMenuExceto("USUARIOS", diego)).isZero(); // Ana não tem o menu

        jdbc.update("UPDATE usuario_painel SET perfil_id = (SELECT id FROM perfil WHERE codigo = 'ADMIN'), ativo = false "
            + "WHERE id = ?", ana);
        assertThat(usuariosRepo.contarAtivosComMenuExceto("USUARIOS", diego)).isZero(); // inativa não conta

        jdbc.update("UPDATE usuario_painel SET ativo = true WHERE id = ?", ana);
        assertThat(usuariosRepo.contarAtivosComMenuExceto("USUARIOS", diego)).isEqualTo(1);
        assertThat(usuariosRepo.contarAtivosComMenuExceto("USUARIOS", ana)).isEqualTo(1);
        assertThat(usuariosRepo.contarAtivosComMenuExceto("ACESSOS", diego)).isEqualTo(1);
    }

    /** Pela API o 422 só acontece em corrida (quem chama também tem o menu); aqui o SQL real conta sem ninguém. */
    @Test
    void desativarOUnicoAtivoComOMenuUsuariosDa422PeloBanco() {
        UUID diego = UUID.fromString(idDe("diego@academia.local"));
        var outro = new UsuarioLogado(UUID.randomUUID(), "Outro", UUID.randomUUID(), "X", "X");
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(outro, null, List.of()));
        try {
            assertThatThrownBy(() -> usuariosDoPainel.alterarAtivo(diego, false))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getCodigo()).isEqualTo("ULTIMO_ADMIN"));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void semOPerfilAdminOPrimeiroAcessoDa503ComLog(CapturedOutput saida) {
        jdbc.execute("TRUNCATE usuario_painel CASCADE");
        jdbc.update("DELETE FROM perfil WHERE codigo = 'ADMIN'");
        var novo = navegador();
        novo.get("/api/auth/estado");

        Resposta resposta = novo.post("/api/auth/primeiro-acesso", Map.of("nome", "Diego",
            "email", "diego@academia.local", "senha", "Senha12345"));

        assertThat(resposta.status()).isEqualTo(503);
        assertThat(resposta.corpo().get("code").asString()).isEqualTo("PERFIL_ADMIN_AUSENTE");
        assertThat(resposta.corpo().get("message").asString()).isEqualTo("Perfil ADMIN não encontrado; confira a migração.");
        assertThat(saida.getOut()).contains("perfil ADMIN ausente no banco").doesNotContain("diego@academia.local");
    }

    @Test
    void primeiroAcessoCriaOAdminComOsQuatroMenus() {
        assertThat(jdbc.queryForObject("SELECT p.codigo FROM usuario_painel u JOIN perfil p ON p.id = u.perfil_id "
            + "WHERE u.email = 'diego@academia.local'", String.class)).isEqualTo("ADMIN");
        assertThat(codigos(admin.get("/api/menus"))).containsExactly("DASHBOARD", "ALUNOS", "ACESSOS", "USUARIOS");
    }
}
