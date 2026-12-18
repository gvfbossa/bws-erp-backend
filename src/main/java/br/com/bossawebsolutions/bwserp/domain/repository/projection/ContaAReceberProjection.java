package br.com.bossawebsolutions.bwserp.domain.repository.projection;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ContaAReceberProjection(UUID vendaId, UUID clienteId, String clienteNome, Instant dataVenda,
        BigDecimal valorTotal, BigDecimal totalPago) {
}
