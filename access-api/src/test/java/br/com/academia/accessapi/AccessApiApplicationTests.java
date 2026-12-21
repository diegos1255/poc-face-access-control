package br.com.academia.accessapi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;

/** Fumaça: o contexto sobe com o PostgreSQL do init.sh e as migrations aplicadas. */
class AccessApiApplicationTests extends IntegracaoBase {

	@Autowired
	private Environment environment;

	@Test
	void sobeOContextoNaPortaDaPocComAsMigrations() {
		assertThat(environment.getProperty("server.port")).isEqualTo("8180");
		assertThat(environment.getProperty("spring.application.name")).isEqualTo("access-api");
		assertThat(jdbc.queryForObject("SELECT count(*) FROM academia.flyway_schema_history WHERE success", Integer.class))
			.isGreaterThanOrEqualTo(2);
	}

}
