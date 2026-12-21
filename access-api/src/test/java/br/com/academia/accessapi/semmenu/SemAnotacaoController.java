package br.com.academia.accessapi.semmenu;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Só nos testes: endpoint sem @Menu nem @SemMenu, que o interceptor precisa recusar (falha fechada, REQ-17). */
@RestController
public class SemAnotacaoController {

    @GetMapping("/api/teste/sem-menu")
    public String semMenu() {
        return "nao deveria chegar aqui";
    }
}
