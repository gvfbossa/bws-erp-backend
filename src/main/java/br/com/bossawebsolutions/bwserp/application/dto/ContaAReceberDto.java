package br.com.bossawebsolutions.bwserp.application.dto;

import br.com.bossawebsolutions.bwserp.domain.enums.StatusFinanceiro;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ContaAReceberDto(UUID vendaId, UUID clienteId, String clienteNome, Instant dataVenda,
        BigDecimal valorTotal, BigDecimal totalPago, BigDecimal saldoAReceber,
        @Schema(allowableValues = {"PENDENTE", "PARCIAL"}) StatusFinanceiro statusFinanceiro) {
}
