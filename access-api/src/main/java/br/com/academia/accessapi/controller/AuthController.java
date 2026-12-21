package br.com.academia.accessapi.controller;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.academia.accessapi.dto.EstadoResposta;
import br.com.academia.accessapi.dto.LoginRequest;
import br.com.academia.accessapi.dto.PrimeiroAcessoRequest;
import br.com.academia.accessapi.dto.UsuarioResposta;
import br.com.academia.accessapi.security.JwtService;
import br.com.academia.accessapi.security.SemMenu;
import br.com.academia.accessapi.security.UsuarioAtual;
import br.com.academia.accessapi.service.AuthService;
import jakarta.validation.Valid;

@SemMenu("login, primeiro acesso, estado e logout: antes de haver perfil")
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;
    private final JwtService jwt;
    private final UsuarioAtual usuarioAtual;

    public AuthController(AuthService auth, JwtService jwt, UsuarioAtual usuarioAtual) {
        this.auth = auth;
        this.jwt = jwt;
        this.usuarioAtual = usuarioAtual;
    }

    @GetMapping("/estado")
    public EstadoResposta estado() {
        return auth.estado(usuarioAtual.obterOuNulo());
    }

    @PostMapping("/primeiro-acesso")
    public ResponseEntity<UsuarioResposta> primeiroAcesso(@Valid @RequestBody PrimeiroAcessoRequest pedido) {
        return ResponseEntity.status(HttpStatus.CREATED).body(auth.primeiroAcesso(pedido));
    }

    @PostMapping("/login")
    public ResponseEntity<UsuarioResposta> login(@Valid @RequestBody LoginRequest pedido) {
        var login = auth.login(pedido);
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, jwt.cookie(login.token()).toString())
            .body(login.usuario());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout() {
        auth.logout(usuarioAtual.obterOuNulo()); // sessão vencida: só apaga o cookie
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, jwt.cookieApagado().toString()).build();
    }
}
