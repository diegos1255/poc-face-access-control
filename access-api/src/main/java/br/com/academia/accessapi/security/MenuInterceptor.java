package br.com.academia.accessapi.security;

import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import br.com.academia.accessapi.repository.PerfilRepository;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * REQ-17: depois da autenticação, confere no banco se o perfil de quem chama tem o menu do endpoint. Método sem
 * @Menu nem @SemMenu é recusado (falha fechada). Rota inexistente e o dispatch de erro passam (404 de sempre).
 */
public class MenuInterceptor implements HandlerInterceptor {

    private final PerfilRepository perfis;
    private final UsuarioAtual usuarioAtual;
    private final RespostaDeErro erro;

    public MenuInterceptor(PerfilRepository perfis, UsuarioAtual usuarioAtual, RespostaDeErro erro) {
        this.perfis = perfis;
        this.usuarioAtual = usuarioAtual;
        this.erro = erro;
    }

    @Override
    public boolean preHandle(HttpServletRequest pedido, HttpServletResponse resposta, Object handler) throws Exception {
        if (pedido.getDispatcherType() == DispatcherType.ERROR || !(handler instanceof HandlerMethod metodo)) {
            return true;
        }
        if (semMenu(metodo)) {
            return true;
        }
        Menu menu = menu(metodo);
        UsuarioLogado logado = usuarioAtual.obterOuNulo();
        if (menu != null && logado != null && perfis.temMenu(logado.perfilId(), menu.value())) {
            return true;
        }
        erro.escrever(resposta, 403, "SEM_PERMISSAO", "seu perfil não tem permissão para isso");
        return false;
    }

    /** A anotação do método vale sobre a da classe. */
    private static boolean semMenu(HandlerMethod metodo) {
        if (metodo.hasMethodAnnotation(SemMenu.class)) {
            return true;
        }
        return !metodo.hasMethodAnnotation(Menu.class) && metodo.getBeanType().isAnnotationPresent(SemMenu.class);
    }

    private static Menu menu(HandlerMethod metodo) {
        Menu doMetodo = metodo.getMethodAnnotation(Menu.class);
        return doMetodo != null ? doMetodo : metodo.getBeanType().getAnnotation(Menu.class);
    }
}
