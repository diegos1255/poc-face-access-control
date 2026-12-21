package br.com.academia.accessapi;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class AccessApiApplication {

	public static void main(String[] args) {
		SpringApplication.run(AccessApiApplication.class, args);
	}

}
