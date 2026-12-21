package br.com.academia.accessapi.security;

import java.io.IOException;
import java.util.List;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.WebUtils;

import br.com.academia.accessapi.repository.UsuarioPainelRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Lê o cookie ACAD_SESSAO a cada pedido e confere no banco se o usuário continua ativo e se a versão da sessão é a
 * mesma: logout e desativação somam 1 na versão, e o JWT antigo deixa de valer na hora.
 */
public class JwtCookieFilter extends OncePerRequestFilter {

    private final JwtService jwt;
    private final UsuarioPainelRepository usuarios;

    public JwtCookieFilter(JwtService jwt, UsuarioPainelRepository usuarios) {
        this.jwt = jwt;
        this.usuarios = usuarios;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest pedido, HttpServletResponse resposta, FilterChain cadeia)
            throws ServletException, IOException {
        Cookie cookie = WebUtils.getCookie(pedido, JwtService.COOKIE);
        // o pedido do face-service já veio autenticado pelo token de serviço (ServiceTokenFilter)
        boolean jaAutenticado = SecurityContextHolder.getContext().getAuthentication() != null;
        if (!jaAutenticado && cookie != null && !cookie.getValue().isBlank()) {
            jwt.ler(cookie.getValue())
                .flatMap(sessao -> usuarios.findById(sessao.usuarioId())
                    .filter(u -> u.isAtivo() && sessao.sessaoVersao() != null && u.getSessaoVersao() == sessao.sessaoVersao()))
                .ifPresent(u -> {
                    var perfil = u.getPerfil();
                    var logado = new UsuarioLogado(u.getId(), u.getNome(), perfil.getId(), perfil.getCodigo(),
                        perfil.getNome());
                    // sem autoridades: quem decide o que pode é o MenuInterceptor, pelo banco (REQ-17)
                    SecurityContextHolder.getContext()
                        .setAuthentication(new UsernamePasswordAuthenticationToken(logado, null, List.of()));
                });
        }
        cadeia.doFilter(pedido, resposta);
    }
}
