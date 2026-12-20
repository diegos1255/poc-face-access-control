package br.com.academia.accessapi;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;

@SpringBootTest
class AccessApiApplicationTests {

	@Autowired
	private Environment environment;

	@Test
	void sobeOContextoNaPortaDaPoc() {
		assertThat(environment.getProperty("server.port")).isEqualTo("8180");
		assertThat(environment.getProperty("spring.application.name")).isEqualTo("access-api");
	}

}
