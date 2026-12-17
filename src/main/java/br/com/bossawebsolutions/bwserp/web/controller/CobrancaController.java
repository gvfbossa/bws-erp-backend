package br.com.bossawebsolutions.bwserp.web.controller;

import br.com.bossawebsolutions.bwserp.application.dto.AssinaturaDto;
import br.com.bossawebsolutions.bwserp.application.dto.JuridicoDto;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.CheckoutService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CobrancaController {

    public static final String CHECKOUT = AssinaturaController.ROTA + "/checkout";
    public static final String PORTAL = AssinaturaController.ROTA + "/portal";

    private final CheckoutService cobranca;

    public CobrancaController(CheckoutService cobranca) {
        this.cobranca = cobranca;
    }

    @PostMapping(CHECKOUT)
    @Operation(summary = "Abrir ou retomar Checkout do próprio tenant",
            description = "Nova tentativa exige manifestações vigentes e oferta. Uma tentativa com prova permite retomada sem corpo.")
    @ApiResponse(responseCode = "200", description = "URL e expiração da sessão hospedada.", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "202", description = "Checkout em processamento. Repetir a consulta pela mesma rota.")
    @ApiResponse(responseCode = "503", description = "Cobrança indisponível.")
    public ResponseEntity<AssinaturaDto.Checkout> contratar(@AuthenticationPrincipal Operador operador,
            @Valid @RequestBody(required = false) JuridicoDto.Contratacao aceite) {
        var checkout = cobranca.contratar(operador, aceite);
        return checkout == null ? ResponseEntity.accepted().build() : ResponseEntity.ok(checkout);
    }

    @PostMapping(PORTAL)
    @Operation(summary = "Abrir o Portal de cobrança do próprio tenant")
    @ApiResponse(responseCode = "200", description = "URL da sessão hospedada do Portal.", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "503", description = "Cobrança indisponível.")
    public AssinaturaDto.Portal portal(@AuthenticationPrincipal Operador operador) {
        return cobranca.portal(operador);
    }
}
