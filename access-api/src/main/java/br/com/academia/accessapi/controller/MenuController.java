package br.com.academia.accessapi.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.academia.accessapi.dto.MenuResposta;
import br.com.academia.accessapi.dto.PerfilResposta;
import br.com.academia.accessapi.security.CodigosDeMenu;
import br.com.academia.accessapi.security.Menu;
import br.com.academia.accessapi.security.SemMenu;
import br.com.academia.accessapi.service.MenuService;

@RestController
public class MenuController {

    private final MenuService menus;

    public MenuController(MenuService menus) {
        this.menus = menus;
    }

    @GetMapping("/api/menus")
    @SemMenu("os menus do próprio perfil: qualquer usuário logado")
    public List<MenuResposta> meusMenus() {
        return menus.meusMenus();
    }

    @GetMapping("/api/perfis")
    @Menu(CodigosDeMenu.USUARIOS)
    public List<PerfilResposta> perfis() {
        return menus.perfis();
    }
}
