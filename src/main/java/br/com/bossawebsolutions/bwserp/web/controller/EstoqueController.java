package br.com.bossawebsolutions.bwserp.web.controller;

import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Ajuste;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Entrada;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.LoteView;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.MovimentoView;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Saldo;
import br.com.bossawebsolutions.bwserp.application.dto.Pagina;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.EstoqueService;
import jakarta.validation.Valid;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/estoque")
public class EstoqueController {

    private final EstoqueService service;

    public EstoqueController(EstoqueService service) {
        this.service = service;
    }

    @GetMapping("/lotes")
    public Pagina<LoteView> listar(@AuthenticationPrincipal Operador op, @RequestParam(required = false) UUID produto,
            @RequestParam(required = false) LocalDate validadeInicio,
            @RequestParam(required = false) LocalDate validadeFim, @RequestParam(required = false) Integer saldoMin,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.listar(op, produto, validadeInicio, validadeFim, saldoMin, page, size);
    }

    @PostMapping("/entradas")
    @ResponseStatus(HttpStatus.CREATED)
    public LoteView entrada(@AuthenticationPrincipal Operador op, @Valid @RequestBody Entrada d) {
        return service.entrada(op, d);
    }

    @PostMapping("/ajustes")
    @ResponseStatus(HttpStatus.CREATED)
    public LoteView ajustar(@AuthenticationPrincipal Operador op, @Valid @RequestBody Ajuste d) {
        return service.ajustar(op, d);
    }

    @GetMapping("/movimentacoes")
    public Pagina<MovimentoView> movimentos(@AuthenticationPrincipal Operador op, @RequestParam(required = false) UUID lote,
            @RequestParam(required = false) Instant inicio, @RequestParam(required = false) Instant fim,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.movimentacoes(op, lote, inicio, fim, page, size);
    }

    @GetMapping("/saldos")
    public Pagina<Saldo> saldos(@AuthenticationPrincipal Operador op, @RequestParam(required = false) UUID produto,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.saldos(op, produto, page, size);
    }
}
