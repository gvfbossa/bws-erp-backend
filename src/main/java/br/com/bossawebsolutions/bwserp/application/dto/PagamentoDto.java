package br.com.bossawebsolutions.bwserp.application.dto;

import br.com.bossawebsolutions.bwserp.domain.enums.Forma;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusFinanceiro;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusPagamento;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class PagamentoDto {

    private PagamentoDto() {
    }

    @Schema(name = "PagamentoCriar", example = "{\"forma\": \"PIX\", \"valor\": 50.0}")
    public record Criar(@NotNull Forma forma, @NotNull @DecimalMin("0.01") @Digits(integer = 17,
            fraction = 2) BigDecimal valor) {
    }

    @Schema(name = "PagamentoView")
    public record View(UUID id, UUID vendaId, UUID usuarioId, BigDecimal valor, Forma forma, Instant recebidoEm,
            StatusPagamento status, String motivoEstorno, Instant estornadoEm, UUID estornadoPor,
            String usuarioNomeNoEvento, String estornadoPorNomeNoEvento) {
    }

    @Schema(name = "PagamentoResumo")
    public record Resumo(BigDecimal totalPago, BigDecimal saldoAReceber, StatusFinanceiro status,
            List<View> pagamentos) {
    }
}
