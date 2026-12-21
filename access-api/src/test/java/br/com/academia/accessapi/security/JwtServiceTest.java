package br.com.academia.accessapi.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import br.com.academia.accessapi.config.AcademiaProperties;

class JwtServiceTest {

    static final Instant AGORA = Instant.parse("2026-12-20T13:00:00Z");
    static final UUID ID = UUID.fromString("c4755810-dd08-433e-9e30-c969843e6f47");

    static JwtService servico(byte[] segredo, Instant agora) {
        var propriedades = new AcademiaProperties(Base64.getEncoder().encodeToString(segredo), null, null, null, null, null);
        return new JwtService(propriedades, Clock.fixed(agora, ZoneOffset.UTC));
    }

    @Test
    void segredoDe16BytesImpedeASubida() {
        assertThatThrownBy(() -> servico(new byte[16], AGORA)).isInstanceOf(IllegalStateException.class)
            .hasMessage("JWT_SEGREDO ausente ou com menos de 32 bytes");
    }

    @Test
    void tokenGeradoELidoComOIdEAVersaoDaSessao() {
        var jwt = servico(new byte[32], AGORA);

        var sessao = jwt.ler(jwt.gerar(ID, 3)).orElseThrow();

        assertThat(sessao.usuarioId()).isEqualTo(ID);
        assertThat(sessao.sessaoVersao()).isEqualTo(3);
    }

    @Test
    void tokenNaoLevaOPerfilNemOPapel() {
        String token = servico(new byte[32], AGORA).gerar(ID, 3);

        String payload = new String(Base64.getUrlDecoder().decode(token.split("\\.")[1]));

        assertThat(payload).contains("\"sv\":3").doesNotContain("papel").doesNotContain("perfil");
    }

    @Test
    void tokenVenceDepoisDe8Horas() {
        String token = servico(new byte[32], AGORA).gerar(ID, 0);

        assertThat(servico(new byte[32], AGORA.plus(Duration.ofHours(8)).minusSeconds(1)).ler(token)).isPresent();
        assertThat(servico(new byte[32], AGORA.plus(Duration.ofHours(8)).plusSeconds(1)).ler(token)).isEmpty();
    }

    @Test
    void tokenDeOutraChaveOuAdulteradoEhRecusado() {
        String token = servico("x".repeat(32).getBytes(), AGORA).gerar(ID, 0);
        var jwt = servico(new byte[32], AGORA);

        assertThat(jwt.ler(token)).isEmpty();
        assertThat(jwt.ler("lixo")).isEmpty();
    }

    @Test
    void cookieHttpOnlySameSiteStrictEApagadoComMaxAgeZero() {
        var jwt = servico(new byte[32], AGORA);

        assertThat(jwt.cookie("t").toString()).contains("HttpOnly", "SameSite=Strict", "Max-Age=28800", "Path=/");
        assertThat(jwt.cookieApagado().toString()).contains("Max-Age=0");
    }
}
