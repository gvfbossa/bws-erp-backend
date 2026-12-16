package br.com.bossawebsolutions.bwserp.web.controller;

import br.com.bossawebsolutions.bwserp.application.service.WebhookStripeService;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.parameters.RequestBody;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class StripeWebhookController {

    public static final String ROTA = "/api/v1/webhooks/stripe";
    private static final int LIMITE_CORPO = 256 * 1024;

    private final WebhookStripeService webhook;

    public StripeWebhookController(WebhookStripeService webhook) {
        this.webhook = webhook;
    }

    @PostMapping(value = ROTA, consumes = "application/json")
    @Operation(summary = "Receber eventos Stripe", security = @SecurityRequirement(name = "stripeSignature"),
            requestBody = @RequestBody(required = true, description = "Snapshot JSON original, até 256 KiB.",
                    content = @Content(mediaType = "application/json", schema = @Schema(type = "object"))))
    @ApiResponse(responseCode = "204", description = "Evento confirmado, duplicado ou irrelevante.")
    @ApiResponse(responseCode = "503", description = "Evento não confirmado. Reenviar.")
    public ResponseEntity<Void> receber(HttpServletRequest request,
            @RequestHeader("Stripe-Signature") String assinatura) throws IOException {
        byte[] corpo = request.getInputStream().readNBytes(LIMITE_CORPO + 1);
        if (corpo.length == 0 || corpo.length > LIMITE_CORPO) {
            throw RegraException.validacao("STRIPE_WEBHOOK_INVALIDO", "Evento de cobrança inválido.");
        }
        webhook.receber(corpo, assinatura);
        return ResponseEntity.noContent().build();
    }
}
