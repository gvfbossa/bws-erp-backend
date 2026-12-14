package br.com.bossawebsolutions.bwserp.web.controller;

import br.com.bossawebsolutions.bwserp.application.dto.DashboardDto;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.DashboardService;
import java.time.LocalDate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {

    private final DashboardService service;

    public DashboardController(DashboardService service) {
        this.service = service;
    }

    @GetMapping
    public DashboardDto.View consultar(@AuthenticationPrincipal Operador op,
            @RequestParam(required = false) LocalDate inicio, @RequestParam(required = false) LocalDate fim) {
        return service.consultar(op, inicio, fim);
    }
}
