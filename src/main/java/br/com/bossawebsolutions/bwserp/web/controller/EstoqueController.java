package br.com.bossawebsolutions.bwserp.web.controller;

import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Ajuste;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Entrada;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.LoteView;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.MovimentoRegistrado;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.MovimentoView;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Saldo;
import br.com.bossawebsolutions.bwserp.application.dto.OperacaoDto;
import br.com.bossawebsolutions.bwserp.application.dto.Pagina;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.EstoqueService;
import br.com.bossawebsolutions.bwserp.application.service.OperacaoService;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/estoque")
public class EstoqueController {

    private final EstoqueService service;

    private final OperacaoService operacoes;

    public EstoqueController(EstoqueService service, OperacaoService operacoes) {
        this.service = service;
        this.operacoes = operacoes;
    }

    @GetMapping("/lotes")
    public Pagina<LoteView> listar(@AuthenticationPrincipal Operador op, @RequestParam(required = false) UUID produto,
            @RequestParam(required = false) LocalDate validadeInicio,
            @RequestParam(required = false) LocalDate validadeFim, @RequestParam(required = false) Integer saldoMin,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.listar(op, produto, validadeInicio, validadeFim, saldoMin, page, size);
    }

    @PostMapping("/entradas")
    @ApiResponse(responseCode = "201", description = "Entrada registrada", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "200", description = "Resultado original", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "Chave reutilizada ou conflito comercial")
    public ResponseEntity<MovimentoRegistrado> entrada(@AuthenticationPrincipal Operador op,
            @RequestHeader("Idempotency-Key") String key, @Valid @RequestBody Entrada d) {
        var r = operacoes.executar(op, key, new OperacaoDto.Entrada(d), MovimentoRegistrado.class);
        return ResponseEntity.status(r.repetido() ? 200 : 201).body(r.valor());
    }

    @PostMapping("/ajustes")
    @ApiResponse(responseCode = "201", description = "Ajuste ou perda registrada", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "200", description = "Resultado original", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "Chave reutilizada ou conflito comercial")
    public ResponseEntity<MovimentoRegistrado> ajustar(@AuthenticationPrincipal Operador op,
            @RequestHeader("Idempotency-Key") String key, @Valid @RequestBody Ajuste d) {
        var r = operacoes.executar(op, key, new OperacaoDto.Ajuste(d), MovimentoRegistrado.class);
        return ResponseEntity.status(r.repetido() ? 200 : 201).body(r.valor());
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
