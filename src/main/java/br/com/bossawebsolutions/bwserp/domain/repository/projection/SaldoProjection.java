package br.com.bossawebsolutions.bwserp.domain.repository.projection;

import java.util.UUID;

/**
 * Resultado de leitura de estoque, independente dos DTOs da aplicação.
 */
public record SaldoProjection(UUID produtoId, String nome, long fisico, long vendavel) {
}
