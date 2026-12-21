package br.com.academia.accessapi.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import br.com.academia.accessapi.dto.AlterarUsuarioRequest;
import br.com.academia.accessapi.dto.NovoUsuarioRequest;
import br.com.academia.accessapi.dto.UsuarioPainelResposta;
import br.com.academia.accessapi.security.CodigosDeMenu;
import br.com.academia.accessapi.security.Menu;
import br.com.academia.accessapi.service.UsuarioPainelService;
import jakarta.validation.Valid;

/** Só com o menu USUARIOS no perfil (REQ-17). */
@Menu(CodigosDeMenu.USUARIOS)
@RestController
@RequestMapping("/api/usuarios")
public class UsuarioPainelController {

    private final UsuarioPainelService usuarios;

    public UsuarioPainelController(UsuarioPainelService usuarios) {
        this.usuarios = usuarios;
    }

    @GetMapping
    public List<UsuarioPainelResposta> listar() {
        return usuarios.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UsuarioPainelResposta criar(@Valid @RequestBody NovoUsuarioRequest pedido) {
        return usuarios.criar(pedido);
    }

    @PatchMapping("/{id}")
    public UsuarioPainelResposta alterar(@PathVariable UUID id, @Valid @RequestBody AlterarUsuarioRequest pedido) {
        return usuarios.alterarAtivo(id, pedido.ativo());
    }
}
