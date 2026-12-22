package br.com.academia.accessapi;

import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Base64;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

import tools.jackson.databind.json.JsonMapper;

/**
 * PostgreSQL 17 do Testcontainers iniciado com o mesmo docker/postgres/init.sh do compose: a aplicação entra como
 * academia_app, como no compose. Nunca usa o banco do compose principal (PJ-06). Um container para todas as classes.
 */
@SpringBootTest
@AutoConfigureMockMvc
public abstract class IntegracaoBase {

    protected static final String SENHA_ACADEMIA = "academia-teste-123";
    protected static final String SENHA_BIOMETRIA = "biometria-teste-123";
    protected static final String SERVICE_TOKEN = "token-de-servico-de-teste";
    protected static final String CHAVE_DADOS = chaveAleatoria();
    protected static final String CHAVE_HMAC = chaveAleatoria();
    private static final String JWT_SEGREDO = chaveAleatoria();

    protected static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17")
        .withCopyFileToContainer(MountableFile.forHostPath(Path.of("../docker/postgres/init.sh"), 0755),
            "/docker-entrypoint-initdb.d/init.sh")
        .withEnv("ACADEMIA_DB_PASSWORD", SENHA_ACADEMIA)
        .withEnv("BIOMETRIA_DB_PASSWORD", SENHA_BIOMETRIA);

    static {
        POSTGRES.start();
    }

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected JsonMapper json;

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registro) {
        registro.add("spring.datasource.url", IntegracaoBase::urlAcademia);
        registro.add("spring.datasource.username", () -> "academia_app");
        registro.add("spring.datasource.password", () -> SENHA_ACADEMIA);
        registro.add("academia.jwt-segredo", () -> JWT_SEGREDO);
        registro.add("academia.chave-dados", () -> CHAVE_DADOS);
        registro.add("academia.chave-hmac", () -> CHAVE_HMAC);
        registro.add("academia.service-token", () -> SERVICE_TOKEN);
        registro.add("academia.face-service.url", FaceServiceFalso::url);
        registro.add("academia.agendamento.ativo", () -> "false"); // o teste chama o job na hora certa
    }

    protected static String urlAcademia() {
        return "jdbc:postgresql://" + POSTGRES.getHost() + ":" + POSTGRES.getMappedPort(5432) + "/academia";
    }

    protected static String chaveAleatoria() {
        byte[] chave = new byte[32];
        new SecureRandom().nextBytes(chave);
        return Base64.getEncoder().encodeToString(chave);
    }

    /** Volta ao que a V5 e a V6 gravam (o MigracaoPerfilTest confere a V5 e a V6); os testes só mexem nestas tabelas. */
    private void restaurarPerfisEMenus() {
        jdbc.update("DELETE FROM menu WHERE codigo NOT IN ('DASHBOARD', 'ALUNOS', 'ACESSOS', 'USUARIOS')");
        jdbc.update("UPDATE menu SET (rotulo, rota, ordem) = (CASE codigo WHEN 'DASHBOARD' THEN 'Dashboard' "
            + "WHEN 'ALUNOS' THEN 'Alunos' WHEN 'ACESSOS' THEN 'Acessos' ELSE 'Usuários' END, '/' || lower(codigo), "
            + "CASE codigo WHEN 'DASHBOARD' THEN 0 WHEN 'ALUNOS' THEN 1 WHEN 'ACESSOS' THEN 2 ELSE 3 END)");
        jdbc.update("DELETE FROM perfil WHERE codigo NOT IN ('ADMIN', 'RECEPCAO')");
        jdbc.update("INSERT INTO perfil (codigo, nome) VALUES ('ADMIN', 'Administrador'), ('RECEPCAO', 'Recepção') "
            + "ON CONFLICT (codigo) DO UPDATE SET nome = EXCLUDED.nome");
        jdbc.update("DELETE FROM perfil_menu");
        jdbc.update("INSERT INTO perfil_menu (perfil_id, menu_id) SELECT p.id, m.id FROM perfil p, menu m "
            + "WHERE p.codigo = 'ADMIN' OR m.codigo IN ('DASHBOARD', 'ALUNOS', 'ACESSOS')");
    }

    @BeforeEach
    void limparBanco() {
        jdbc.execute("TRUNCATE acesso, consentimento, pendencia_biometria, aluno, tentativa_login, usuario_painel CASCADE");
        restaurarPerfisEMenus(); // a carga da V5 e da V6: os testes de menu mexem em perfil_menu pelo banco, como o DBeaver
        FaceServiceFalso.reiniciar();
    }

    protected Navegador navegador() {
        return new Navegador(mvc, json);
    }
}
