package br.com.academia.accessapi.arquitetura;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import br.com.academia.accessapi.IntegracaoBase;
import br.com.academia.accessapi.security.Menu;
import br.com.academia.accessapi.security.SemMenu;

/** REQ-17: todo método de controller da aplicação declara o menu (@Menu) ou o motivo de não ter (@SemMenu). */
class MenuEmTodoEndpointTest extends IntegracaoBase {

    private static final String APLICACAO = "br.com.academia.accessapi";
    /** Controller só dos testes, sem anotação de propósito (MenuIntegracaoTest confere o 403). */
    private static final String SO_DE_TESTE = APLICACAO + ".semmenu";

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping rotas;

    private List<HandlerMethod> daAplicacao() {
        return rotas.getHandlerMethods().values().stream()
            .filter(m -> m.getBeanType().getPackageName().startsWith(APLICACAO))
            .filter(m -> !m.getBeanType().getPackageName().startsWith(SO_DE_TESTE))
            .toList();
    }

    private static boolean tem(HandlerMethod m, Class<? extends java.lang.annotation.Annotation> tipo) {
        return m.hasMethodAnnotation(tipo) || m.getBeanType().isAnnotationPresent(tipo);
    }

    private static String nome(HandlerMethod m) {
        return m.getBeanType().getSimpleName() + "." + m.getMethod().getName();
    }

    @Test
    void todoEndpointDaAplicacaoTemMenuOuSemMenu() {
        List<String> semAnotacao = daAplicacao().stream().filter(m -> !tem(m, Menu.class) && !tem(m, SemMenu.class))
            .map(MenuEmTodoEndpointTest::nome).toList();

        assertThat(daAplicacao()).hasSizeGreaterThan(15);
        assertThat(semAnotacao).isEmpty();
    }

    @Test
    void nenhumMetodoTemMenuESemMenuAoMesmoTempo() {
        List<String> comAsDuas = daAplicacao().stream()
            .filter(m -> m.hasMethodAnnotation(Menu.class) && m.hasMethodAnnotation(SemMenu.class)
                || m.getBeanType().isAnnotationPresent(Menu.class) && m.getBeanType().isAnnotationPresent(SemMenu.class))
            .map(MenuEmTodoEndpointTest::nome).toList();

        assertThat(comAsDuas).isEmpty();
    }
}
