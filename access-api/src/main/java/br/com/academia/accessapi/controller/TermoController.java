package br.com.academia.accessapi.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.academia.accessapi.dto.TermoResposta;
import br.com.academia.accessapi.service.TermoService;

@RestController
public class TermoController {

    private final TermoService termo;

    public TermoController(TermoService termo) {
        this.termo = termo;
    }

    @GetMapping("/api/termo")
    public TermoResposta vigente() {
        return termo.vigente();
    }
}
