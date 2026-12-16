package br.com.bossawebsolutions.bwserp.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.bossawebsolutions.bwserp.domain.enums.ModalidadeAssinatura;
import br.com.bossawebsolutions.bwserp.domain.enums.SituacaoAssinatura;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class CicloComercialTest {

    private static final Instant AGORA = Instant.parse("2026-12-16T12:00:00Z");
    private static final Instant FIM = AGORA.plus(Duration.ofDays(31));
    private static final Instant CARENCIA = FIM.plus(Duration.ofHours(72));

    @Test
    void primeiroPagamentoAtivaSomenteCadastroPendenteERenovaPeloFimDaFatura() {
        Empresa empresa = Empresa.aguardandoAtivacao("Empresa sintética", null, null,
                new EnderecoCadastral("01000000", "Rua sintética", "1", null, "Bairro", "Cidade", "SP"));
        var assinatura = vincular(empresa);
        assertThat(assinatura.elegivel(AGORA)).isFalse();
        assertThat(empresa.isAtivacaoPendente()).isTrue();

        assinatura.aplicarCicloStripe("in_primeira", FIM, false, null, null, false, AGORA);
        assertThat(empresa.isAtivacaoPendente()).isFalse();
        assertThat(assinatura.elegivel(AGORA)).isTrue();

        Instant renovada = FIM.plus(Duration.ofDays(31));
        assinatura.aplicarCicloStripe("in_renovacao", renovada, false, null, null, false, FIM);
        assinatura.aplicarCicloStripe("in_primeira", FIM, false, null, null, false, FIM);
        assertThat(assinatura.getPagoAte()).isEqualTo(renovada);
    }

    @Test
    void carenciaNaoAcumulaEmNovasFalhasERegularizacaoRestauraAcesso() {
        var assinatura = vincular(new Empresa("Empresa sintética"));
        assinatura.aplicarCicloStripe("in_primeira", FIM, false, null, null, false, AGORA);
        assinatura.aplicarCicloStripe(null, null, true, null, null, false, FIM);
        assinatura.aplicarCicloStripe(null, null, true, null, null, false, FIM.plusSeconds(30));
        assertThat(assinatura.getCarenciaAte()).isEqualTo(CARENCIA);
        assertThat(assinatura.elegivel(CARENCIA.minusNanos(1))).isTrue();
        assertThat(assinatura.elegivel(CARENCIA)).isFalse();
        assertThat(assinatura.permiteCheckout(CARENCIA)).isFalse();
        assinatura.aplicarCicloStripe("in_regularizada", FIM.plus(Duration.ofDays(31)),
                false, null, null, false, CARENCIA);
        assertThat(assinatura.getCarenciaAte()).isNull();
        assertThat(assinatura.elegivel(CARENCIA)).isTrue();
    }

    @Test
    void cancelamentoAgendadoInterrompeNoFimPagoEReversaoRestauraRenovacao() {
        var assinatura = vincular(new Empresa("Empresa sintética"));
        assinatura.aplicarCicloStripe("in_primeira", FIM, true, FIM, null, false, AGORA);
        assertThat(assinatura.elegivel(FIM.minusNanos(1))).isTrue();
        assertThat(assinatura.elegivel(FIM)).isFalse();
        assertThat(assinatura.getCarenciaAte()).isNull();
        assertThat(assinatura.permiteCheckout(FIM)).isFalse();

        assinatura.aplicarCicloStripe(null, null, true, null, null, false, FIM);
        assertThat(assinatura.elegivel(FIM)).isTrue();
        assinatura.aplicarCicloStripe(null, null, false, FIM, FIM, false, FIM);
        assertThat(assinatura.situacaoEm(FIM)).isEqualTo(SituacaoAssinatura.CANCELADA);
        assertThat(assinatura.permiteCheckout(FIM)).isTrue();
        assinatura.vincularAssinaturaStripe("sub_nova", "price_sintetico", FIM);
        assertThat(assinatura.getPagoAte()).isNull();
        assertThat(assinatura.getStripeCustomerId()).isEqualTo("cus_sintetico");
        assertThat(assinatura.getEmpresa().isAtivo()).isTrue();
    }

    @Test
    void fimRemotoPorInadimplenciaAntesDoPrazoPreservaCarencia() {
        var assinatura = vincular(new Empresa("Empresa sintética"));
        assinatura.aplicarCicloStripe("in_primeira", FIM, false, null, null, false, AGORA);
        assinatura.aplicarCicloStripe(null, null, false, null, FIM, true, FIM);
        assertThat(assinatura.elegivel(CARENCIA.minusSeconds(1))).isTrue();
        assertThat(assinatura.elegivel(CARENCIA)).isFalse();
        assertThat(assinatura.situacaoEm(CARENCIA)).isEqualTo(SituacaoAssinatura.CANCELADA);
        assertThat(assinatura.permiteCheckout(CARENCIA)).isTrue();
    }

    @Test
    void gratuidadeValidaBloqueiaCobrancaEEncerramentoExigeNovaContratacaoExpressa() {
        var assinatura = Assinatura.pendente(new Empresa("Empresa sintética"));
        assinatura.concederVip(AGORA, FIM);
        assertThat(assinatura.permiteCheckout(AGORA)).isFalse();
        assertThatThrownBy(() -> assinatura.vincularClienteStripe("cus_sintetico", false))
                .isInstanceOf(RegraException.class);
        assinatura.registrarExpiracao(FIM);
        assertThat(assinatura.getModalidade()).isEqualTo(ModalidadeAssinatura.VIP);
        assertThat(assinatura.getStripeCustomerId()).isNull();
        assinatura.iniciarContratacao(FIM);
        assertThat(assinatura.getModalidade()).isEqualTo(ModalidadeAssinatura.COMERCIAL);
        assertThat(assinatura.elegivel(FIM)).isFalse();

        var interna = Assinatura.interna(Empresa.inicial("Tenant interno"));
        assertThat(interna.permiteCheckout(FIM)).isFalse();
        assertThat(interna.permitePortal()).isFalse();
    }

    private static Assinatura vincular(Empresa empresa) {
        var assinatura = Assinatura.pendente(empresa);
        assinatura.iniciarContratacao(AGORA);
        assinatura.vincularClienteStripe("cus_sintetico", false);
        assinatura.vincularAssinaturaStripe("sub_sintetica", "price_sintetico", AGORA);
        return assinatura;
    }
}
