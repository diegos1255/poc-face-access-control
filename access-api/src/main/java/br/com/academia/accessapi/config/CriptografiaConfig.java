package br.com.academia.accessapi.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import br.com.academia.accessapi.service.CifradorDados;

@Configuration
public class CriptografiaConfig {

    /** Chave ausente ou com outro tamanho: a aplicação não sobe (CMP-11). */
    @Bean
    CifradorDados cifradorDados(AcademiaProperties propriedades) {
        return CifradorDados.deBase64(propriedades.chaveDados(), propriedades.chaveHmac());
    }
}
