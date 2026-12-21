package br.com.academia.accessapi.security;

import java.io.IOException;

import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** O token CSRF é carregado sob demanda: em GET /api/auth/estado ele é lido para o cookie XSRF-TOKEN ser gravado. */
public class CsrfCookieFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest pedido, HttpServletResponse resposta, FilterChain cadeia)
            throws ServletException, IOException {
        if ("GET".equals(pedido.getMethod()) && "/api/auth/estado".equals(pedido.getRequestURI())) {
            CsrfToken token = (CsrfToken) pedido.getAttribute(CsrfToken.class.getName());
            if (token != null) {
                token.getToken();
            }
        }
        cadeia.doFilter(pedido, resposta);
    }
}
