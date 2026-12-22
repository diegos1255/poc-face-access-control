package br.com.academia.accessapi.migracao;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.DriverManager;
import java.util.Map;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import br.com.academia.accessapi.IntegracaoBase;

/** REQ-17 e REQ-19: a V5 converte o papel em perfil e a V6 põe o Dashboard primeiro (num esquema só de cada teste). */
class MigracaoPerfilTest extends IntegracaoBase {

    @Test
    void v5ConverteOPapelEmPerfilApagaAColunaESomaUmNaSessao() throws Exception {
        emEsquemaIsolado("migracao_v5", (fonte, esquema) -> {
            migrar(fonte, esquema, "4");
            var banco = new JdbcTemplate(fonte);
            banco.execute("SET search_path = " + esquema);
            banco.update("INSERT INTO usuario_painel (id, nome, email, senha_hash, papel, ativo, sessao_versao, "
                + "created_date, updated_date) VALUES (gen_random_uuid(), 'A', 'a@x', 'h', 'ADMIN', true, 3, now(), now()),"
                + " (gen_random_uuid(), 'R', 'r@x', 'h', 'RECEPCAO', true, 0, now(), now())");

            migrar(fonte, esquema, "5");

            banco.execute("SET search_path = " + esquema);
            var linhas = banco.queryForList("SELECT u.email, p.codigo, u.sessao_versao FROM usuario_painel u "
                + "JOIN perfil p ON p.id = u.perfil_id ORDER BY u.email");
            assertThat(linhas).containsExactly(
                Map.of("email", "a@x", "codigo", "ADMIN", "sessao_versao", 4),
                Map.of("email", "r@x", "codigo", "RECEPCAO", "sessao_versao", 1));
            assertThat(banco.queryForList("SELECT p.codigo AS perfil, m.codigo AS menu, m.rotulo, m.rota, m.ordem "
                + "FROM perfil_menu pm JOIN perfil p ON p.id = pm.perfil_id JOIN menu m ON m.id = pm.menu_id "
                + "ORDER BY p.codigo, m.ordem")).containsExactly(
                    Map.of("perfil", "ADMIN", "menu", "ALUNOS", "rotulo", "Alunos", "rota", "/alunos", "ordem", 1),
                    Map.of("perfil", "ADMIN", "menu", "ACESSOS", "rotulo", "Acessos", "rota", "/acessos", "ordem", 2),
                    Map.of("perfil", "ADMIN", "menu", "USUARIOS", "rotulo", "Usuários", "rota", "/usuarios", "ordem", 3),
                    Map.of("perfil", "RECEPCAO", "menu", "ALUNOS", "rotulo", "Alunos", "rota", "/alunos", "ordem", 1),
                    Map.of("perfil", "RECEPCAO", "menu", "ACESSOS", "rotulo", "Acessos", "rota", "/acessos", "ordem", 2));
            // a sessao_versao + 1 derruba o cookie antigo: o JwtCookieFilter compara a versão (AuthIntegracaoTest,
            // depoisDoLogoutOCookieAntigoDeixaDeValer)
            assertThat(banco.queryForObject("SELECT count(*) FROM information_schema.columns WHERE table_schema = ? "
                + "AND table_name = 'usuario_painel' AND column_name = 'papel'", Integer.class, esquema)).isZero();
        });
    }

    @Test
    void v6PoeODashboardPrimeiroNosDoisPerfisMesmoComUmDashboardCriadoAMao() throws Exception {
        emEsquemaIsolado("migracao_v6", (fonte, esquema) -> {
            migrar(fonte, esquema, "5");
            var banco = new JdbcTemplate(fonte);
            banco.execute("SET search_path = " + esquema);
            // o Diego testou pelo DBeaver: um DASHBOARD à mão, já ligado ao ADMIN, e um perfil criado à mão
            banco.update("INSERT INTO menu (codigo, rotulo, rota, ordem) VALUES ('DASHBOARD', 'Painel', '/dashboard', 9)");
            banco.update("INSERT INTO perfil_menu SELECT p.id, m.id FROM perfil p, menu m "
                + "WHERE p.codigo = 'ADMIN' AND m.codigo = 'DASHBOARD'");
            banco.update("INSERT INTO perfil (codigo, nome) VALUES ('GERENTE', 'Gerente')");

            migrar(fonte, esquema, "latest");

            banco.execute("SET search_path = " + esquema);
            assertThat(banco.queryForList("SELECT p.codigo FROM perfil_menu pm JOIN perfil p ON p.id = pm.perfil_id "
                + "JOIN menu m ON m.id = pm.menu_id WHERE m.codigo = 'DASHBOARD' ORDER BY p.codigo", String.class))
                .containsExactly("ADMIN", "RECEPCAO");
            assertThat(banco.queryForObject("SELECT count(*) FROM menu WHERE codigo = 'DASHBOARD'", Integer.class))
                .isEqualTo(1);
        });
    }

    @Test
    void v6NumBancoLimpoCriaODashboardComOrdemZero() throws Exception {
        emEsquemaIsolado("migracao_v6_limpo", (fonte, esquema) -> {
            migrar(fonte, esquema, "latest");
            var banco = new JdbcTemplate(fonte);
            banco.execute("SET search_path = " + esquema);
            assertThat(banco.queryForMap("SELECT rotulo, rota, ordem FROM menu WHERE codigo = 'DASHBOARD'"))
                .isEqualTo(Map.of("rotulo", "Dashboard", "rota", "/dashboard", "ordem", 0));
            assertThat(banco.queryForList("SELECT p.codigo FROM perfil_menu pm JOIN perfil p ON p.id = pm.perfil_id "
                + "JOIN menu m ON m.id = pm.menu_id WHERE m.codigo = 'DASHBOARD' ORDER BY p.codigo", String.class))
                .containsExactly("ADMIN", "RECEPCAO");
        });
    }

    interface CorpoDoTeste {
        void executar(SingleConnectionDataSource fonte, String esquema) throws Exception;
    }

    /** Um esquema só do teste, criado vazio pelo superusuário e apagado no fim, mesmo com falha. */
    void emEsquemaIsolado(String esquema, CorpoDoTeste corpo) throws Exception {
        try (var su = DriverManager.getConnection(urlAcademia(), POSTGRES.getUsername(), POSTGRES.getPassword())) {
            su.createStatement().execute("DROP SCHEMA IF EXISTS " + esquema + " CASCADE");
            su.createStatement().execute("CREATE SCHEMA " + esquema + " AUTHORIZATION academia_app");
        }
        var fonte = new SingleConnectionDataSource(urlAcademia(), "academia_app", SENHA_ACADEMIA, true);
        try {
            corpo.executar(fonte, esquema);
        } finally {
            fonte.destroy();
            try (var su = DriverManager.getConnection(urlAcademia(), POSTGRES.getUsername(), POSTGRES.getPassword())) {
                su.createStatement().execute("DROP SCHEMA IF EXISTS " + esquema + " CASCADE");
            }
        }
    }

    /** Aplica as migrações do access-api no esquema até a versão {@code alvo} ("latest" para todas). */
    static void migrar(SingleConnectionDataSource fonte, String esquema, String alvo) {
        Flyway.configure().dataSource(fonte).schemas(esquema).defaultSchema(esquema).createSchemas(false)
            .target(alvo).load().migrate();
    }
}
