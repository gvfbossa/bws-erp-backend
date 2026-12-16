package br.com.bossawebsolutions.bwserp.application.dto;

import br.com.bossawebsolutions.bwserp.domain.enums.ModalidadeAssinatura;
import br.com.bossawebsolutions.bwserp.domain.enums.SituacaoAssinatura;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class AssinaturaDto {

    private AssinaturaDto() {
    }

    public record Situacao(UUID empresaId, ModalidadeAssinatura modalidade, SituacaoAssinatura situacao,
            boolean empresaAtiva, boolean ativacaoPendente, boolean elegivel, Instant pagoAte, Instant carenciaAte,
            Instant gratuidadeInicio, Instant gratuidadeFim, Instant cancelamentoAgendadoEm,
            Instant encerradaEm, List<String> acoesPermitidas) {
    }

    public record EmpresaResumo(UUID id, String nome, boolean ativo, boolean ativacaoPendente,
            ModalidadeAssinatura modalidade, SituacaoAssinatura situacao, boolean elegivel) {
    }

    public record ConcessaoVip(@NotBlank @Size(max = 240) String motivo, Instant terminaEm) {
    }

    public record RevogacaoVip(@NotBlank @Size(max = 240) String motivo) {
    }

    public record Checkout(String url, Instant expiraEm) {
    }

    public record Portal(String url) {
    }

    public record ReceitaRecorrente(String moeda, long assinaturasAtivas, long receitaMensalRecorrenteContratadaCentavos) {
    }

    public record Contagem(ModalidadeAssinatura modalidade, SituacaoAssinatura situacao, long total) {
    }
}
