package br.com.academia.accessapi.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.academia.accessapi.dto.DashboardResposta;
import br.com.academia.accessapi.security.CodigosDeMenu;
import br.com.academia.accessapi.security.Menu;
import br.com.academia.accessapi.service.DashboardService;

@RestController
public class DashboardController {

    private final DashboardService dashboard;

    public DashboardController(DashboardService dashboard) {
        this.dashboard = dashboard;
    }

    @GetMapping("/api/dashboard")
    @Menu(CodigosDeMenu.DASHBOARD)
    public DashboardResposta dashboard() {
        return dashboard.montar();
    }
}
