package br.com.bossawebsolutions.bwserp.web.controller;

import br.com.bossawebsolutions.bwserp.application.dto.ContaAReceberDto;
import br.com.bossawebsolutions.bwserp.application.dto.Pagina;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.VendaService;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusFinanceiro;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/financeiro")
public class FinanceiroController {

    private final VendaService vendas;

    public FinanceiroController(VendaService vendas) {
        this.vendas = vendas;
    }

    @Operation(summary = "Listar contas a receber",
            description = "Vendas confirmadas com saldo atual positivo, de qualquer data.")
    @GetMapping("/contas-a-receber")
    public Pagina<ContaAReceberDto> contasAReceber(@AuthenticationPrincipal Operador op,
            @RequestParam(required = false) UUID cliente,
            @Parameter(schema = @Schema(allowableValues = {"PENDENTE", "PARCIAL"}))
            @RequestParam(required = false) StatusFinanceiro statusFinanceiro,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return vendas.contasAReceber(op, cliente, statusFinanceiro, page, size);
    }
}
