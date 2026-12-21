package br.com.academia.accessapi.migracao;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.DriverManager;
import java.util.Map;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import br.com.academia.accessapi.IntegracaoBase;

/** REQ-17: a V5 converte o papel antigo em perfil e invalida as sessões abertas (num esquema só deste teste). */
class MigracaoPerfilTest extends IntegracaoBase {

    @Test
    void v5ConverteOPapelEmPerfilApagaAColunaESomaUmNaSessao() throws Exception {
        String esquema = "migracao_v5";
        try (var su = DriverManager.getConnection(urlAcademia(), POSTGRES.getUsername(), POSTGRES.getPassword())) {
            su.createStatement().execute("DROP SCHEMA IF EXISTS " + esquema + " CASCADE");
            su.createStatement().execute("CREATE SCHEMA " + esquema + " AUTHORIZATION academia_app");
        }
        var fonte = new SingleConnectionDataSource(urlAcademia(), "academia_app", SENHA_ACADEMIA, true);
        try {
            Flyway.configure().dataSource(fonte).schemas(esquema).defaultSchema(esquema).createSchemas(false)
                .target("4").load().migrate();
            var banco = new JdbcTemplate(fonte);
            banco.execute("SET search_path = " + esquema);
            banco.update("INSERT INTO usuario_painel (id, nome, email, senha_hash, papel, ativo, sessao_versao, "
                + "created_date, updated_date) VALUES (gen_random_uuid(), 'A', 'a@x', 'h', 'ADMIN', true, 3, now(), now()),"
                + " (gen_random_uuid(), 'R', 'r@x', 'h', 'RECEPCAO', true, 0, now(), now())");

            Flyway.configure().dataSource(fonte).schemas(esquema).defaultSchema(esquema).createSchemas(false)
                .load().migrate();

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
        } finally {
            fonte.destroy();
            try (var su = DriverManager.getConnection(urlAcademia(), POSTGRES.getUsername(), POSTGRES.getPassword())) {
                su.createStatement().execute("DROP SCHEMA IF EXISTS " + esquema + " CASCADE");
            }
        }
    }
}
