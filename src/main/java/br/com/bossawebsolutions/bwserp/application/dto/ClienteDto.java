package br.com.bossawebsolutions.bwserp.application.dto;

import br.com.bossawebsolutions.bwserp.domain.enums.TipoCliente;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public final class ClienteDto {

    private ClienteDto() {
    }

    @Schema(name = "ClienteCriar", example = "{\"nome\": \"Cliente sintético\", \"tipo\": \"MERCADO\"}")
    public record Criar(@NotBlank @Size(max = 160) String nome, @Size(max = 30) String documento,
            @Size(max = 30) String telefone, @NotNull TipoCliente tipo) {
    }

    @Schema(name = "ClienteEditar")
    public record Editar(@Size(min = 1, max = 160) String nome, @Size(max = 30) String documento,
            @Size(max = 30) String telefone, TipoCliente tipo, Boolean ativo, @NotNull @PositiveOrZero Long version) {
    }

    @Schema(name = "ClienteView")
    public record View(UUID id, String nome, String documento, String telefone, TipoCliente tipo, boolean ativo,
            @Schema(accessMode = Schema.AccessMode.READ_ONLY, requiredMode = Schema.RequiredMode.REQUIRED,
            minimum = "0") long version) {
    }
}
