package br.com.academia.accessapi.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import br.com.academia.accessapi.repository.PerfilRepository;
import br.com.academia.accessapi.security.MenuInterceptor;
import br.com.academia.accessapi.security.RespostaDeErro;
import br.com.academia.accessapi.security.UsuarioAtual;

@Configuration
public class MenuConfig implements WebMvcConfigurer {

    private final PerfilRepository perfis;
    private final UsuarioAtual usuarioAtual;
    private final RespostaDeErro erro;

    public MenuConfig(PerfilRepository perfis, UsuarioAtual usuarioAtual, RespostaDeErro erro) {
        this.perfis = perfis;
        this.usuarioAtual = usuarioAtual;
        this.erro = erro;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registro) {
        registro.addInterceptor(new MenuInterceptor(perfis, usuarioAtual, erro));
    }
}
