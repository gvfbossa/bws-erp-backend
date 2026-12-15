package br.com.bossawebsolutions.bwserp.application.dto;

import br.com.bossawebsolutions.bwserp.domain.enums.TipoOperacao;
import com.fasterxml.jackson.annotation.JsonRawValue;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import io.swagger.v3.oas.annotations.media.DiscriminatorMapping;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.UUID;

public final class OperacaoDto {

    private OperacaoDto() {
    }

    @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "tipo")
    @JsonSubTypes({
        @JsonSubTypes.Type(value = Confirmar.class, name = "VENDA"),
        @JsonSubTypes.Type(value = Receber.class, name = "RECEBIMENTO"),
        @JsonSubTypes.Type(value = Cancelar.class, name = "CANCELAMENTO"),
        @JsonSubTypes.Type(value = Estornar.class, name = "ESTORNO"),
        @JsonSubTypes.Type(value = Entrada.class, name = "ENTRADA"),
        @JsonSubTypes.Type(value = Ajuste.class, name = "AJUSTE")
    })
    @Schema(discriminatorProperty = "tipo",
            oneOf = { Confirmar.class, Receber.class, Cancelar.class, Estornar.class, Entrada.class, Ajuste.class },
            discriminatorMapping = {
                @DiscriminatorMapping(value = "VENDA", schema = Confirmar.class),
                @DiscriminatorMapping(value = "RECEBIMENTO", schema = Receber.class),
                @DiscriminatorMapping(value = "CANCELAMENTO", schema = Cancelar.class),
                @DiscriminatorMapping(value = "ESTORNO", schema = Estornar.class),
                @DiscriminatorMapping(value = "ENTRADA", schema = Entrada.class),
                @DiscriminatorMapping(value = "AJUSTE", schema = Ajuste.class)
            })
    public sealed interface Intencao permits Confirmar, Receber, Cancelar, Estornar, Entrada, Ajuste {

        default UUID vendaId() {
            return null;
        }

        default UUID pagamentoId() {
            return null;
        }

        default TipoOperacao escopo() {
            return switch (this) {
                case Confirmar ignorada -> TipoOperacao.VENDA;
                case Receber ignorada -> TipoOperacao.RECEBIMENTO;
                case Cancelar ignorada -> TipoOperacao.CANCELAMENTO;
                case Estornar ignorada -> TipoOperacao.ESTORNO;
                case Entrada ignorada -> TipoOperacao.ESTOQUE;
                case Ajuste ignorada -> TipoOperacao.ESTOQUE;
            };
        }
    }

    public record Confirmar(@NotNull @Valid VendaDto.Criar dados) implements Intencao {
    }

    public record Receber(@NotNull UUID vendaId, @NotNull @Valid PagamentoDto.Criar dados) implements Intencao {
    }

    public record Cancelar(@NotNull UUID vendaId, @NotNull @Valid VendaDto.Motivo dados) implements Intencao {
    }

    public record Estornar(@NotNull UUID vendaId, @NotNull UUID pagamentoId, @NotNull @Valid VendaDto.Motivo dados)
            implements Intencao {
    }

    public record Entrada(@NotNull @Valid EstoqueDto.Entrada dados) implements Intencao {
    }

    public record Ajuste(@NotNull @Valid EstoqueDto.Ajuste dados) implements Intencao {
    }

    public record Referencia(UUID id, String chave, TipoOperacao escopo, UUID vendaId, UUID pagamentoId,
            Instant criadaEm, Instant concluidaEm) {
    }

    public record Detalhe(Referencia operacao, short versaoConteudo, Intencao intencao,
            @JsonRawValue @Schema(type = "object", oneOf = { VendaDto.View.class, PagamentoDto.View.class,
                    EstoqueDto.MovimentoRegistrado.class }) String resultado) {
    }
}
