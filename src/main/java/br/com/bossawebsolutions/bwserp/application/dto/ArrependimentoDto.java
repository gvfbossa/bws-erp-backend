package br.com.bossawebsolutions.bwserp.application.dto;

import br.com.bossawebsolutions.bwserp.domain.entity.SolicitacaoArrependimento;
import br.com.bossawebsolutions.bwserp.domain.enums.ResultadoArrependimento;
import br.com.bossawebsolutions.bwserp.domain.enums.SituacaoArrependimento;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class ArrependimentoDto {

    private ArrependimentoDto() {
    }

    @Schema(name = "ArrependimentoPedido")
    public record Pedido(@NotNull UUID tentativaId) {
    }

    @Schema(name = "ArrependimentoConclusao")
    public record Conclusao(@NotNull ResultadoArrependimento resultado, @NotBlank @Size(max = 1000) String fundamentacao,
            @Size(max = 255) String referenciaReembolso) {
    }

    @Schema(name = "ArrependimentoContratacao")
    public record Contratacao(UUID tentativaId, Instant iniciadaEm, boolean vinculada) {
    }

    @Schema(name = "ArrependimentoProtocolo")
    public record Protocolo(UUID protocolo, UUID tentativaId, Instant recebidaEm, SituacaoArrependimento situacao,
            Instant analisadaEm, Instant concluidaEm, ResultadoArrependimento resultado, String fundamentacao) {

        public static Protocolo de(SolicitacaoArrependimento pedido) {
            return new Protocolo(pedido.getId(), pedido.getTentativaId(), pedido.getCreatedAt(), pedido.getSituacao(),
                    pedido.getAnalisadaEm(), pedido.getConcluidaEm(), pedido.getResultado(), pedido.getFundamentacao());
        }
    }

    @Schema(name = "ArrependimentoResumo")
    public record Resumo(Protocolo solicitacao, UUID empresaId, UUID solicitanteId) {

        public static Resumo de(SolicitacaoArrependimento pedido) {
            return new Resumo(Protocolo.de(pedido), pedido.getEmpresaId(), pedido.getSolicitanteId());
        }
    }

    @Schema(name = "ArrependimentoDetalhe")
    public record Detalhe(Resumo resumo, UUID analistaId, UUID concluinteId, String stripeSessionId,
            String stripeSubscriptionId, Boolean stripeModoLive, String referenciaReembolso) {
    }
}
