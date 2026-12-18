package br.com.bossawebsolutions.bwserp.web.controller;

import br.com.bossawebsolutions.bwserp.application.dto.ArrependimentoDto;
import br.com.bossawebsolutions.bwserp.application.dto.Pagina;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.ArrependimentoService;
import br.com.bossawebsolutions.bwserp.domain.enums.SituacaoArrependimento;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ArrependimentoController {

    public static final String ROTA = AssinaturaController.ROTA + "/arrependimentos";
    public static final String PROTOCOLO = ROTA + "/{protocolo}";
    public static final String CONTRATACOES = ROTA + "/contratacoes";
    public static final String PLATAFORMA = "/api/v1/plataforma/arrependimentos";
    public static final String DETALHE_ADMINISTRATIVO = PLATAFORMA + "/{protocolo}";

    private final ArrependimentoService service;

    public ArrependimentoController(ArrependimentoService service) {
        this.service = service;
    }

    @PostMapping(value = ROTA, consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Solicitar arrependimento de uma contratação da própria empresa")
    @ApiResponse(responseCode = "201", description = "Recebimento confirmado após persistência.",
            useReturnTypeSchema = true, headers = @Header(name = "Location", description = "Rota de consulta do protocolo.",
                    schema = @Schema(type = "string")))
    @ApiResponse(responseCode = "200", description = "Solicitação já registrada para esta contratação.", useReturnTypeSchema = true)
    public ResponseEntity<ArrependimentoDto.Protocolo> solicitar(@AuthenticationPrincipal Operador operador,
            @Valid @RequestBody ArrependimentoDto.Pedido pedido) {
        var resultado = service.solicitar(operador, pedido.tentativaId());
        var protocolo = resultado.valor();
        if (resultado.repetido()) {
            return ResponseEntity.ok(protocolo);
        }
        return ResponseEntity.created(URI.create(ROTA + "/" + protocolo.protocolo())).body(protocolo);
    }

    @GetMapping(ROTA)
    public Pagina<ArrependimentoDto.Protocolo> listar(@AuthenticationPrincipal Operador operador,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.listarProprias(operador, page, size);
    }

    @GetMapping(CONTRATACOES)
    public Pagina<ArrependimentoDto.Contratacao> listarContratacoes(@AuthenticationPrincipal Operador operador,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.listarContratacoes(operador, page, size);
    }

    @GetMapping(PROTOCOLO)
    public ArrependimentoDto.Protocolo consultar(@AuthenticationPrincipal Operador operador, @PathVariable UUID protocolo) {
        return service.consultarPropria(operador, protocolo);
    }

    @GetMapping(PLATAFORMA)
    public Pagina<ArrependimentoDto.Resumo> listarAdministrativas(@AuthenticationPrincipal Operador operador,
            @RequestParam(required = false) SituacaoArrependimento situacao,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.listarAdministrativas(operador, situacao, page, size);
    }

    @GetMapping(DETALHE_ADMINISTRATIVO)
    public ArrependimentoDto.Detalhe detalhar(@AuthenticationPrincipal Operador operador, @PathVariable UUID protocolo) {
        return service.consultarAdministrativa(operador, protocolo);
    }

    @PostMapping(DETALHE_ADMINISTRATIVO + "/analise")
    public ArrependimentoDto.Detalhe iniciarAnalise(@AuthenticationPrincipal Operador operador,
            @PathVariable UUID protocolo) {
        return service.iniciarAnalise(operador, protocolo);
    }

    @PostMapping(value = DETALHE_ADMINISTRATIVO + "/conclusao", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ArrependimentoDto.Detalhe concluir(@AuthenticationPrincipal Operador operador, @PathVariable UUID protocolo,
            @Valid @RequestBody ArrependimentoDto.Conclusao dados) {
        return service.concluir(operador, protocolo, dados);
    }
}
