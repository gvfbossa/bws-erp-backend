package br.com.bossawebsolutions.bwserp.domain.repository.projection;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Soma dos recebimentos válidos de uma venda, sem carregar seu histórico.
 */
public record TotalRecebidoProjection(UUID vendaId, BigDecimal totalRecebido) {
}
