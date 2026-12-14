package br.com.bossawebsolutions.bwserp.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

public final class ProdutoDto {

    private ProdutoDto() {
    }

    @Schema(name = "ProdutoCriar",
            example = "{\"sku\": \"PROD-SINTETICO-01\", \"nome\": \"Produto demonstrativo\", \"descricao\": \"Embalagem unitária\", \"pesoGramas\": 250, \"precoVenda\": 6.0, \"perecivel\": true}")
    public record Criar(@NotBlank @Size(max = 64) String sku, @NotBlank @Size(max = 160) String nome,
            @Size(max = 2000) String descricao, @Positive Integer pesoGramas,
            @NotNull @DecimalMin("0.01") @Digits(integer = 17, fraction = 2) BigDecimal precoVenda,
            @NotNull Boolean perecivel) {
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
