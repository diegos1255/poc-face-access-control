package br.com.academia.accessapi.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Segredos e endereços lidos do .env (seção 8 da spec). Validados por quem usa cada um, na subida. */
@ConfigurationProperties(prefix = "academia")
public record AcademiaProperties(
        String jwtSegredo,
        String chaveDados,
        String chaveHmac,
        String termoVersaoAtual,
        String serviceToken,
        FaceService faceService) {

    public record FaceService(String url, Duration timeoutCadastro, Duration timeoutExclusao) {
    }
}
