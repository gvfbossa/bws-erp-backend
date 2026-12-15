package br.com.bossawebsolutions.bwserp.application.dto;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED;
import br.com.bossawebsolutions.bwserp.domain.enums.Canal;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusFinanceiro;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusVenda;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class VendaDto {

    private VendaDto() {
    }

    @Schema(name = "VendaItem")
    public record Item(@NotNull UUID produtoId, @Schema(requiredMode = REQUIRED) @Min(1) int quantidade,
            @NotNull @DecimalMin("0.01") @Digits(integer = 17, fraction = 2) BigDecimal precoEsperado) {
    }

    @Schema(name = "VendaCriar",
            example = "{\"clienteId\": \"00000000-0000-0000-0000-000000000003\", \"canal\": \"VENDA_DIRETA\", \"itens\": [{\"produtoId\": \"00000000-0000-0000-0000-000000000001\", \"quantidade\": 20, \"precoEsperado\": 2.50}], \"pagamentoInicial\": {\"forma\": \"PIX\", \"valor\": 50.0}}")
    public record Criar(UUID clienteId, @NotNull Canal canal,
            @NotEmpty @Size(max = 100) List<@NotNull @Valid Item> itens, @Valid PagamentoDto.Criar pagamentoInicial) {
    }

    @Schema(name = "VendaMotivo", example = "{\"motivo\": \"Correção sintética\"}")
    public record Motivo(@NotBlank @Size(max = 500) String motivo) {
    }

    @Schema(name = "VendaItemView")
    public record ItemView(UUID id, UUID produtoId, UUID loteId, int quantidade, BigDecimal valorUnitario,
            BigDecimal custoUnitarioSnapshot) {
    }

    @Schema(name = "VendaView")
    public record View(UUID id, UUID usuarioId, UUID clienteId, Instant dataVenda, Canal canal, StatusVenda status,
            BigDecimal valorTotal, List<ItemView> itens, PagamentoDto.Resumo financeiro, String motivoCancelamento,
            Instant canceladaEm, UUID canceladaPor, String usuarioNomeNoEvento, String canceladaPorNomeNoEvento) {
    }

    @Schema(name = "VendaLista")
    public record Lista(UUID id, UUID usuarioId, UUID clienteId, Instant dataVenda, Canal canal, StatusVenda status,
            BigDecimal valorTotal, BigDecimal totalPago, BigDecimal saldoAReceber, StatusFinanceiro statusFinanceiro,
            String usuarioNomeNoEvento) {
    }

    @Schema(name = "ComercialIndicadores")
    public record Indicadores(BigDecimal faturamento, BigDecimal recebimentos, BigDecimal saldoAReceber,
            BigDecimal custoHistorico, BigDecimal lucroBruto) {
    }
}
