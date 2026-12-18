package br.com.bossawebsolutions.bwserp.domain.entity;

import static br.com.bossawebsolutions.bwserp.domain.enums.ResultadoArrependimento.ACOLHIDA_COM_REEMBOLSO;
import static br.com.bossawebsolutions.bwserp.domain.enums.ResultadoArrependimento.ACOLHIDA_SEM_REEMBOLSO;
import static br.com.bossawebsolutions.bwserp.domain.enums.ResultadoArrependimento.NAO_ACOLHIDA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.bossawebsolutions.bwserp.domain.enums.ResultadoArrependimento;
import br.com.bossawebsolutions.bwserp.domain.enums.SituacaoArrependimento;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SolicitacaoArrependimentoTest {

    private static final Instant RECEBIMENTO = Instant.parse("2026-12-18T12:00:00Z");

    @Test
    void exigeAnaliseEConservaAutoriaEDatasEmRepeticoes() {
        var pedido = pedido();
        UUID analista = UUID.randomUUID();
        UUID concluinte = UUID.randomUUID();
        Instant analise = RECEBIMENTO.plusSeconds(60);
        Instant conclusao = analise.plusSeconds(60);
        assertThat(pedido.getSituacao()).isEqualTo(SituacaoArrependimento.RECEBIDA);
        assertThat(pedido.getResultado()).isNull();
        assertThat(pedido.getReferenciaReembolso()).isNull();

        assertThatThrownBy(() -> pedido.concluir(concluinte, conclusao, NAO_ACOLHIDA, "Análise registrada", null))
                .isInstanceOf(RegraException.class)
                .hasFieldOrPropertyWithValue("code", "SITUACAO_ARREPENDIMENTO_INCOMPATIVEL");

        pedido.iniciarAnalise(analista, analise);
        pedido.iniciarAnalise(concluinte, conclusao);
        assertThat(pedido.getAnalistaId()).isEqualTo(analista);
        assertThat(pedido.getAnalisadaEm()).isEqualTo(analise);
        assertThat(pedido.getSituacao()).isEqualTo(SituacaoArrependimento.EM_ANALISE);

        pedido.concluir(concluinte, conclusao, ACOLHIDA_COM_REEMBOLSO, "Verificado no painel.", "re_Sintetico");
        pedido.concluir(concluinte, conclusao.plusSeconds(20), ACOLHIDA_COM_REEMBOLSO,
                "  Verificado no painel. ", "re_Sintetico");
        assertThat(pedido.getSituacao()).isEqualTo(SituacaoArrependimento.CONCLUIDA);
        assertThat(pedido.getConcluinteId()).isEqualTo(concluinte);
        assertThat(pedido.getConcluidaEm()).isEqualTo(conclusao);
        assertThat(pedido.getReferenciaReembolso()).isEqualTo("re_Sintetico");
        assertThatThrownBy(() -> pedido.iniciarAnalise(analista, conclusao))
                .isInstanceOf(RegraException.class);
        assertThatThrownBy(() -> pedido.concluir(concluinte, conclusao, NAO_ACOLHIDA, "Outra decisão.", null))
                .isInstanceOf(RegraException.class);
    }

    @Test
    void exigeFundamentacaoEReferenciaSomenteQuandoHaReembolso() {
        var pedido = pedido();
        UUID operador = UUID.randomUUID();
        pedido.iniciarAnalise(operador, RECEBIMENTO);
        conclusaoInvalida(pedido, operador, ACOLHIDA_COM_REEMBOLSO, "Análise registrada", null);
        conclusaoInvalida(pedido, operador, ACOLHIDA_COM_REEMBOLSO, "Análise registrada", "pi_NaoEReembolso");
        conclusaoInvalida(pedido, operador, ACOLHIDA_SEM_REEMBOLSO, "Análise registrada", "re_Sintetico");
        conclusaoInvalida(pedido, operador, NAO_ACOLHIDA, "   ", null);

        pedido.concluir(operador, RECEBIMENTO, ACOLHIDA_SEM_REEMBOLSO, "Cobrança não liquidada.", null);
        assertThat(pedido.getResultado()).isEqualTo(ACOLHIDA_SEM_REEMBOLSO);
        assertThat(pedido.getReferenciaReembolso()).isNull();
    }

    private static void conclusaoInvalida(SolicitacaoArrependimento pedido, UUID operador,
            ResultadoArrependimento resultado, String motivo, String referencia) {
        assertThatThrownBy(() -> pedido.concluir(operador, RECEBIMENTO, resultado, motivo, referencia))
                .isInstanceOf(RegraException.class)
                .hasFieldOrPropertyWithValue("code", "CONCLUSAO_ARREPENDIMENTO_INVALIDA");
        assertThat(pedido.getSituacao()).isEqualTo(SituacaoArrependimento.EM_ANALISE);
    }

    private static SolicitacaoArrependimento pedido() {
        return new SolicitacaoArrependimento(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), RECEBIMENTO);
    }
}
