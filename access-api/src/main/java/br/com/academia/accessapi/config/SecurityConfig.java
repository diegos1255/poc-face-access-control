package br.com.academia.accessapi.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.session.NullAuthenticatedSessionStrategy;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

import br.com.academia.accessapi.security.CsrfCookieFilter;
import br.com.academia.accessapi.security.JwtCookieFilter;
import br.com.academia.accessapi.security.JwtService;
import br.com.academia.accessapi.security.RespostaDeErro;
import br.com.academia.accessapi.security.ServiceTokenFilter;
import br.com.academia.accessapi.repository.UsuarioPainelRepository;

@Configuration
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    SecurityFilterChain filtros(HttpSecurity http, JwtService jwt, UsuarioPainelRepository usuarios,
            RespostaDeErro erro, AcademiaProperties propriedades) throws Exception {
        http
            .csrf(csrf -> csrf
                .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                // o painel manda o valor puro do cookie XSRF-TOKEN no cabeçalho X-XSRF-TOKEN
                .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
                // sem isso, cada pedido autenticado pelo cookie JWT apagaria o cookie XSRF-TOKEN
                // (CsrfAuthenticationStrategy), e o POST seguinte do painel levaria 403
                .sessionAuthenticationStrategy(new NullAuthenticatedSessionStrategy())
                .ignoringRequestMatchers("/api/acessos"))
            .sessionManagement(sessao -> sessao.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .httpBasic(basic -> basic.disable())
            .formLogin(form -> form.disable())
            .logout(logout -> logout.disable())
            .requestCache(cache -> cache.disable())
            .authorizeHttpRequests(rotas -> rotas
                .requestMatchers(HttpMethod.GET, "/api/auth/estado").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/primeiro-acesso", "/api/auth/login", "/api/auth/logout").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/acessos").hasRole(ServiceTokenFilter.PAPEL)
                .requestMatchers("/api/usuarios/**", "/api/usuarios").hasRole("ADMIN")
                .anyRequest().authenticated())
            .exceptionHandling(excecoes -> excecoes
                .authenticationEntryPoint((pedido, resposta, e) ->
                    erro.escrever(resposta, 401, "NAO_AUTENTICADO", "faça login para continuar"))
                .accessDeniedHandler((pedido, resposta, e) -> {
                    if (e instanceof CsrfException) {
                        erro.escrever(resposta, 403, "CSRF_INVALIDO", "token CSRF ausente ou inválido; recarregue a página");
                    } else {
                        erro.escrever(resposta, 403, "SEM_PERMISSAO", "seu perfil não tem permissão para isso");
                    }
                }))
            .addFilterBefore(new JwtCookieFilter(jwt, usuarios), UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(new ServiceTokenFilter(propriedades.serviceToken(), erro), JwtCookieFilter.class)
            .addFilterAfter(new CsrfCookieFilter(), CsrfFilter.class);
        return http.build();
    }
}
