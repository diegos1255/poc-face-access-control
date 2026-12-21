package br.com.academia.accessapi.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** O usuário logado vem sempre do contexto de segurança, nunca do payload (PJ-02). */
@Component
public class UsuarioAtual {

    public UsuarioLogado obter() {
        Authentication autenticacao = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacao != null && autenticacao.getPrincipal() instanceof UsuarioLogado usuario) {
            return usuario;
        }
        throw new IllegalStateException("sem usuário logado no contexto de segurança");
    }

    public UsuarioLogado obterOuNulo() {
        Authentication autenticacao = SecurityContextHolder.getContext().getAuthentication();
        return autenticacao != null && autenticacao.getPrincipal() instanceof UsuarioLogado usuario ? usuario : null;
    }
}
