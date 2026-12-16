package br.com.bossawebsolutions.bwserp.application.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ContratacaoDto {

    private ContratacaoDto() {
    }

    public record Credencial(UUID fluxo, UUID usuarioId, Instant expiraEm, @JsonIgnore String token) {

        @Override
        public String toString() {
            return "ContratacaoDto.Credencial[token omitido]";
        }
    }

    @Schema(name = "ContratacaoAcesso")
    public record Acesso(UUID fluxo, UUID usuarioId, Instant expiraEm, String csrfToken) {

        @Override
        public String toString() {
            return "ContratacaoDto.Acesso[csrf omitido]";
        }
    }

    @Schema(name = "ContratacaoCheckout")
    public record Checkout(String clientSecret, Instant expiraEm) {

        @Override
        public String toString() {
            return "ContratacaoDto.Checkout[expiraEm=" + expiraEm + "]";
        }
    }

    @Schema(name = "ContratacaoAndamento")
    public record Andamento(EstadoContratacao estado, List<AcaoContratacao> acoesPermitidas) {
    }
}
