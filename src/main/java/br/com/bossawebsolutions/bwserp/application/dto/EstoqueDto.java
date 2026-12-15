package br.com.bossawebsolutions.bwserp.application.dto;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;
import br.com.bossawebsolutions.bwserp.domain.enums.Movimento;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class EstoqueDto {

    private EstoqueDto() {
    }

    @Schema(name = "EstoqueEntrada",
            example = "{\"produtoId\": \"00000000-0000-0000-0000-000000000001\", \"codigoLote\": \"LOTE-DEMO-01\", \"fabricacao\": \"2026-11-01\", \"validade\": \"2026-12-01\", \"custoUnitario\": 2.0, \"quantidade\": 100}")
    public record Entrada(@NotNull UUID produtoId, @NotBlank @Size(max = 80) String codigoLote, LocalDate fabricacao,
            LocalDate validade, @NotNull @DecimalMin("0.00") @Digits(integer = 17,
            fraction = 2) BigDecimal custoUnitario, @Schema(requiredMode = REQUIRED) @Min(1) int quantidade) {
    }

    @Schema(name = "EstoqueAjuste",
            example = "{\"loteId\": \"00000000-0000-0000-0000-000000000002\", \"deltaQuantidade\": -2, \"motivo\": \"Perda sintética\", \"tipo\": \"PERDA\"}")
    public record Ajuste(@NotNull UUID loteId, @Schema(requiredMode = REQUIRED) int deltaQuantidade,
            @NotBlank @Size(max = 500) String motivo, @NotNull Movimento tipo) {
    }

    @Schema(name = "EstoqueLoteView")
    public record LoteView(UUID id, UUID produtoId, String codigo, LocalDate fabricacao, LocalDate validade,
            BigDecimal custoUnitario, int saldoAtual, long version) {
    }

    @Schema(name = "EstoqueMovimentoView")
    public record MovimentoView(UUID id, UUID loteId, UUID itemVendaId, UUID usuarioId, Movimento tipo,
            int deltaQuantidade, String motivo, Instant criadoEm, String usuarioNomeNoEvento) {
    }

    @Schema(name = "EstoqueMovimentoRegistrado")
    public record MovimentoRegistrado(MovimentoView movimento, LoteView loteAposOperacao) {
    }

    @Schema(name = "EstoqueSaldo")
    public record Saldo(UUID produtoId, String nome, long fisico, long vendavel) {
    }

    @Schema(name = "EstoquePedido")
    public record Pedido(int quantidade, BigDecimal precoEsperado) {
    }

    @Schema(name = "EstoqueAlocacao")
    public record Alocacao(UUID itemId, UUID produtoId, UUID loteId, int quantidade, BigDecimal valorUnitario,
            BigDecimal custoUnitario) {
    }

    @Schema(name = "EstoqueDevolucao")
    public record Devolucao(UUID itemId, UUID loteId, int quantidade) {
    }
}
