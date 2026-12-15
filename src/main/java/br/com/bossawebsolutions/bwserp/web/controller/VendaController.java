package br.com.bossawebsolutions.bwserp.web.controller;

import br.com.bossawebsolutions.bwserp.application.dto.PagamentoDto;
import br.com.bossawebsolutions.bwserp.application.dto.OperacaoDto;
import br.com.bossawebsolutions.bwserp.application.dto.Pagina;
import br.com.bossawebsolutions.bwserp.application.dto.VendaDto.Criar;
import br.com.bossawebsolutions.bwserp.application.dto.VendaDto.Lista;
import br.com.bossawebsolutions.bwserp.application.dto.VendaDto.Motivo;
import br.com.bossawebsolutions.bwserp.application.dto.VendaDto.View;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.OperacaoService;
import br.com.bossawebsolutions.bwserp.application.service.VendaService;
import br.com.bossawebsolutions.bwserp.domain.enums.Canal;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusVenda;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/vendas")
public class VendaController {

    private final VendaService service;

    private final OperacaoService operacoes;

    public VendaController(VendaService service, OperacaoService operacoes) {
        this.service = service;
        this.operacoes = operacoes;
    }

    @Operation(summary = "Confirmar venda",
            description = "Idempotência por empresa, operador e chave; primeira criação retorna 201, repetição retorna 200; conteúdo divergente retorna 409. Preço esperado obrigatório e total calculado no servidor. Divergência de preço retorna 409 PRECO_DIVERGENTE.")
    @ApiResponses({ @ApiResponse(responseCode = "201", description = "Venda criada",
            content = @Content(schema = @Schema(implementation = View.class))), @ApiResponse(responseCode = "200",
            description = "Venda original", content = @Content(schema = @Schema(implementation = View.class))),
            @ApiResponse(responseCode = "409", description = "PRECO_DIVERGENTE, chave reutilizada ou conflito comercial") })
    @PostMapping
    public ResponseEntity<View> criar(@AuthenticationPrincipal Operador op,
            @RequestHeader("Idempotency-Key") String key, @Valid @RequestBody Criar d) {
        var r = operacoes.executar(op, key, new OperacaoDto.Confirmar(d), View.class);
        return ResponseEntity.status(r.repetido() ? 200 : 201).body(r.valor());
    }

    @GetMapping
    public Pagina<Lista> listar(@AuthenticationPrincipal Operador op, @RequestParam(required = false) LocalDate inicio,
            @RequestParam(required = false) LocalDate fim, @RequestParam(required = false) Canal canal,
            @RequestParam(required = false) StatusVenda status, @RequestParam(required = false) UUID cliente,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.listar(op, inicio, fim, canal, status, cliente, page, size);
    }

    @GetMapping("/{id}")
    public View consultar(@AuthenticationPrincipal Operador op, @PathVariable UUID id) {
        return service.consultar(op, id);
    }

    @ApiResponse(responseCode = "409", description = "Conflito comercial ou chave reutilizada")
    @PostMapping("/{id}/cancelamento")
    public View cancelar(@AuthenticationPrincipal Operador op, @PathVariable UUID id,
            @RequestHeader("Idempotency-Key") String key, @Valid @RequestBody Motivo d) {
        return operacoes.executar(op, key, new OperacaoDto.Cancelar(id, d), View.class).valor();
    }

    @Operation(summary = "Registrar recebimento manual",
            description = "Idempotência por empresa, venda, operador e chave. Novo recebimento de venda sem cliente deve quitar integralmente o saldo, inclusive após estorno; parcial retorna 409. Repetição retorna o pagamento original sem novo lançamento. Não executa transação bancária.")
    @ApiResponses({ @ApiResponse(responseCode = "201", description = "Recebimento criado",
            content = @Content(schema = @Schema(implementation = PagamentoDto.View.class))),
            @ApiResponse(responseCode = "200", description = "Recebimento original",
            content = @Content(schema = @Schema(implementation = PagamentoDto.View.class))) })
    @PostMapping("/{id}/pagamentos")
    public ResponseEntity<PagamentoDto.View> receber(@AuthenticationPrincipal Operador op, @PathVariable UUID id,
            @RequestHeader("Idempotency-Key") String key, @Valid @RequestBody PagamentoDto.Criar d) {
        var r = operacoes.executar(op, key, new OperacaoDto.Receber(id, d), PagamentoDto.View.class);
        return ResponseEntity.status(r.repetido() ? 200 : 201).body(r.valor());
    }

    @PostMapping("/{id}/pagamentos/{pagamentoId}/estorno")
    public PagamentoDto.View estornar(@AuthenticationPrincipal Operador op, @PathVariable UUID id,
            @PathVariable UUID pagamentoId, @RequestHeader("Idempotency-Key") String key, @Valid @RequestBody Motivo d) {
        return operacoes.executar(op, key, new OperacaoDto.Estornar(id, pagamentoId, d), PagamentoDto.View.class)
                .valor();
    }
}
