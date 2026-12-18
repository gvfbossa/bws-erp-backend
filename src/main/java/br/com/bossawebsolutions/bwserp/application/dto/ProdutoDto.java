package br.com.bossawebsolutions.bwserp.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public final class ProdutoDto {

    private ProdutoDto() {
    }

    @Schema(name = "ProdutoCriar",
            example = "{\"sku\": \"PROD-SINTETICO-01\", \"nome\": \"Produto demonstrativo\", \"descricao\": \"Embalagem unitária\", \"pesoGramas\": 250, \"precoVenda\": 6.0, \"perecivel\": true}")
    public record Criar(@NotBlank @Size(max = 64) String sku, @NotBlank @Size(max = 160) String nome,
            @Size(max = 2000) String descricao, @Positive Integer pesoGramas,
            @NotNull @DecimalMin("0.01") @Digits(integer = 17, fraction = 2) BigDecimal precoVenda,
            @NotNull Boolean perecivel, @Valid EstoqueInicial estoqueInicial) {

        public Criar(String sku, String nome, String descricao, Integer pesoGramas, BigDecimal precoVenda,
                Boolean perecivel) {
            this(sku, nome, descricao, pesoGramas, precoVenda, perecivel, null);
        }
    }

    @Schema(name = "ProdutoEstoqueInicial")
    public record EstoqueInicial(
            @NotNull @Positive Integer quantidade,
            @NotNull @DecimalMin("0.00") @Digits(integer = 17, fraction = 2) BigDecimal custoUnitario,
            @Size(max = 80) @Schema(description = "Gerado quando omitido") String codigoLote,
            LocalDate fabricacao,
            @Schema(description = "Obrigatória para produtos perecíveis") LocalDate validade) {
    }

    @Schema(name = "ProdutoEditar")
    public record Editar(@Size(min = 1, max = 64) String sku, @Size(min = 1, max = 160) String nome,
            @Size(max = 2000) String descricao, @Positive Integer pesoGramas, @DecimalMin("0.01") @Digits(integer = 17,
            fraction = 2) BigDecimal precoVenda, Boolean perecivel, Boolean ativo) {
    }

    @Schema(name = "ProdutoView")
    public record View(UUID id, String sku, String nome, String descricao, Integer pesoGramas, BigDecimal precoVenda,
            boolean perecivel, boolean ativo) {
    }
}
