package br.com.bossawebsolutions.bwserp.web.controller;

import br.com.bossawebsolutions.bwserp.application.dto.Pagina;
import br.com.bossawebsolutions.bwserp.application.dto.ProdutoDto;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.ProdutoService;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/produtos")
public class ProdutoController {

    private final ProdutoService service;

    public ProdutoController(ProdutoService service) {
        this.service = service;
    }

    @GetMapping
    public Pagina<ProdutoDto.View> listar(@AuthenticationPrincipal Operador op,
            @RequestParam(required = false) String nome,
            @RequestParam(required = false) Boolean ativo, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.listar(op, nome, ativo, page, size);
    }

    @GetMapping("/{id}")
    public ProdutoDto.View consultar(@AuthenticationPrincipal Operador op, @PathVariable UUID id) {
        return service.consultar(op, id);
    }

    @PostMapping
    @ApiResponse(responseCode = "201", description = "Produto cadastrado", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "200", description = "Produto de cadastro repetido", useReturnTypeSchema = true)
    public ResponseEntity<ProdutoDto.View> criar(@AuthenticationPrincipal Operador op,
            @Parameter(description = "Obrigatória quando estoqueInicial for informado")
            @RequestHeader(name = "Idempotency-Key", required = false) String chave,
            @Valid @RequestBody ProdutoDto.Criar d) {
        var resultado = service.criar(op, chave, d);
        return ResponseEntity.status(resultado.repetido() ? 200 : 201).body(resultado.valor());
    }

    @PatchMapping("/{id}")
    public ProdutoDto.View editar(@AuthenticationPrincipal Operador op, @PathVariable UUID id,
            @Valid @RequestBody ProdutoDto.Editar d) {
        return service.editar(op, id, d);
    }
}
