package br.com.academia.accessapi.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * POST /api/acessos só com o X-Service-Token do face-service (seção 5); sem ele ou com outro valor, 401 na hora,
 * mesmo com o cookie de um usuário do painel. Comparação em tempo constante.
 */
public class ServiceTokenFilter extends OncePerRequestFilter {

    public static final String CABECALHO = "X-Service-Token";
    public static final String PAPEL = "SERVICO";

    private final byte[] esperado;
    private final RespostaDeErro erro;

    public ServiceTokenFilter(String token, RespostaDeErro erro) {
        if (token == null || token.isBlank() || "troque".equals(token)) {
            throw new IllegalStateException("SERVICE_TOKEN ausente: rode scripts/gerar_env.py");
        }
        this.esperado = token.getBytes(StandardCharsets.UTF_8);
        this.erro = erro;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest pedido) {
        return !("POST".equals(pedido.getMethod()) && "/api/acessos".equals(pedido.getRequestURI()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest pedido, HttpServletResponse resposta, FilterChain cadeia)
            throws ServletException, IOException {
        String recebido = pedido.getHeader(CABECALHO);
        if (recebido == null || !MessageDigest.isEqual(recebido.getBytes(StandardCharsets.UTF_8), esperado)) {
            erro.escrever(resposta, 401, "TOKEN_INVALIDO", "cabeçalho X-Service-Token ausente ou inválido");
            return;
        }
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("face-service",
            null, List.of(new SimpleGrantedAuthority("ROLE_" + PAPEL))));
        cadeia.doFilter(pedido, resposta);
    }
}
