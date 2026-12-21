package br.com.academia.accessapi.security;

import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

import javax.crypto.SecretKey;

import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import br.com.academia.accessapi.config.AcademiaProperties;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/** JWT da sessão do painel no cookie ACAD_SESSAO: id, papel e versão da sessão (CMP-09). */
@Component
public class JwtService {

    public static final String COOKIE = "ACAD_SESSAO";
    public static final Duration VALIDADE = Duration.ofHours(8);
    private static final int TAMANHO_MINIMO = 32;

    private final SecretKey chave;
    private final Clock relogio;

    public JwtService(AcademiaProperties propriedades, Clock relogio) {
        this.chave = chaveDe(propriedades.jwtSegredo());
        this.relogio = relogio;
    }

    static SecretKey chaveDe(String base64) {
        byte[] bytes;
        try {
            bytes = base64 == null ? new byte[0] : Base64.getDecoder().decode(base64.strip());
        } catch (IllegalArgumentException e) {
            bytes = new byte[0];
        }
        if (bytes.length < TAMANHO_MINIMO) {
            throw new IllegalStateException("JWT_SEGREDO ausente ou com menos de 32 bytes");
        }
        return Keys.hmacShaKeyFor(bytes);
    }

    public String gerar(UUID usuarioId, String papel, int sessaoVersao) {
        var agora = relogio.instant();
        return Jwts.builder()
            .subject(usuarioId.toString())
            .claim("papel", papel)
            .claim("sv", sessaoVersao)
            .issuedAt(Date.from(agora))
            .expiration(Date.from(agora.plus(VALIDADE)))
            .signWith(chave)
            .compact();
    }

    public Optional<Sessao> ler(String token) {
        try {
            var claims = Jwts.parser().verifyWith(chave).clock(() -> Date.from(relogio.instant())).build()
                .parseSignedClaims(token).getPayload();
            return Optional.of(new Sessao(UUID.fromString(claims.getSubject()), claims.get("sv", Integer.class)));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public ResponseCookie cookie(String token) {
        return ResponseCookie.from(COOKIE, token).httpOnly(true).sameSite("Strict").path("/").maxAge(VALIDADE).build();
    }

    public ResponseCookie cookieApagado() {
        return ResponseCookie.from(COOKIE, "").httpOnly(true).sameSite("Strict").path("/").maxAge(0).build();
    }

    public record Sessao(UUID usuarioId, Integer sessaoVersao) {
    }
}
