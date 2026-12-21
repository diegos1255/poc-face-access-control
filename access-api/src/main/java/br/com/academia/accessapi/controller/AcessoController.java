package br.com.academia.accessapi.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.academia.accessapi.dto.AcessoItem;
import br.com.academia.accessapi.dto.AcessoRequest;
import br.com.academia.accessapi.dto.AcessoResposta;
import br.com.academia.accessapi.security.CodigosDeMenu;
import br.com.academia.accessapi.security.Menu;
import br.com.academia.accessapi.security.SemMenu;
import br.com.academia.accessapi.service.AcessoService;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/acessos")
public class AcessoController {

    private final AcessoService acessos;

    public AcessoController(AcessoService acessos) {
        this.acessos = acessos;
    }

    /** Só o face-service, com X-Service-Token (ServiceTokenFilter). */
    @PostMapping
    @SemMenu("chamado pelo face-service com X-Service-Token, sem usuário do painel")
    public AcessoResposta registrar(@Valid @RequestBody AcessoRequest pedido) {
        return acessos.registrar(pedido);
    }

    @GetMapping
    @Menu(CodigosDeMenu.ACESSOS)
    public List<AcessoItem> listar(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
            @RequestParam(required = false) UUID alunoId) {
        return acessos.listar(data, alunoId);
    }
}
