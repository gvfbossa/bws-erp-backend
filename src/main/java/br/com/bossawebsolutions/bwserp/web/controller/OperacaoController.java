package br.com.bossawebsolutions.bwserp.web.controller;

import br.com.bossawebsolutions.bwserp.application.dto.OperacaoDto.Detalhe;
import br.com.bossawebsolutions.bwserp.application.dto.OperacaoDto.Intencao;
import br.com.bossawebsolutions.bwserp.application.dto.OperacaoDto.Referencia;
import br.com.bossawebsolutions.bwserp.application.dto.Pagina;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.OperacaoService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import java.util.UUID;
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
@RequestMapping("/api/v1/operacoes")
public class OperacaoController {

    private final OperacaoService operacoes;

    public OperacaoController(OperacaoService operacoes) {
        this.operacoes = operacoes;
    }

    @Operation(summary = "Preparar intenção comercial sem executar a operação")
    @PostMapping
    public Referencia preparar(@AuthenticationPrincipal Operador op, @RequestHeader("Idempotency-Key") String chave,
            @Valid @RequestBody Intencao d) {
        return operacoes.preparar(op, chave, d);
    }

    @GetMapping
    public Pagina<Referencia> listar(@AuthenticationPrincipal Operador op, @RequestParam(required = false) String chave,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return operacoes.listar(op, chave, page, size);
    }

    @GetMapping("/{id}")
    public Detalhe consultar(@AuthenticationPrincipal Operador op, @PathVariable UUID id) {
        return operacoes.consultar(op, id);
    }
}
