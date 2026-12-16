package br.com.bossawebsolutions.bwserp.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.bossawebsolutions.bwserp.domain.enums.ModalidadeAssinatura;
import br.com.bossawebsolutions.bwserp.domain.enums.SituacaoAssinatura;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class AssinaturaTest {

    private final Instant inicio = Instant.parse("2030-01-01T12:00:00Z");
    private final EnderecoCadastral endereco = new EnderecoCadastral("01000000", "Rua Sintética", "1", null,
            "Bairro", "Cidade", "SP");

    @Test
    void vipTemTerminoExclusivoEReativacaoInvalidaGeracaoAnterior() {
        var empresa = Empresa.aguardandoAtivacao("Responsável sintético", null, null, endereco);
        var assinatura = Assinatura.pendente(empresa);
        assertThat(assinatura.permiteCobranca(inicio)).isTrue();
        assertThat(assinatura.elegivel(inicio)).isFalse();
        Instant fim = inicio.plusSeconds(60);
        assinatura.concederVip(inicio, fim);
        long geracao = assinatura.getGeracaoAcesso();
        assertThat(empresa.isAtivacaoPendente()).isFalse();
        assertThat(assinatura.elegivel(fim.minusNanos(1))).isTrue();
        assertThat(assinatura.elegivel(fim)).isFalse();
        assertThat(assinatura.situacaoEm(fim)).isEqualTo(SituacaoAssinatura.SEM_COBERTURA);
        assertThat(assinatura.permiteCobranca(fim)).isTrue();

        assinatura.registrarExpiracao(fim.plusSeconds(5));
        assertThat(assinatura.getEncerradaEm()).isEqualTo(fim);
        assinatura.concederVip(fim, null);
        assertThat(assinatura.getGeracaoAcesso()).isGreaterThan(geracao);
        assertThat(assinatura.elegivel(fim.plusSeconds(300))).isTrue();
        assertThat(assinatura.permiteCobranca(fim)).isFalse();
        assinatura.revogarVip(fim.plusSeconds(300));
        assertThat(assinatura.getModalidade()).isEqualTo(ModalidadeAssinatura.VIP);
        assertThat(assinatura.getEncerradaEm()).isEqualTo(fim.plusSeconds(300));
        assertThat(empresa.isAtivo()).isTrue();
        assertThat(assinatura.elegivel(fim.plusSeconds(300))).isFalse();
    }

    @Test
    void internaTemCoberturaPermanenteEImpedeOperacoesVip() {
        var assinatura = Assinatura.interna(Empresa.inicial("Interna sintética"));
        assertThat(assinatura.elegivel(inicio.plusSeconds(10_000_000))).isTrue();
        assertThat(assinatura.permiteCobranca(inicio)).isFalse();
        assertThatThrownBy(() -> assinatura.concederVip(inicio, null)).isInstanceOf(RegraException.class);
        assertThatThrownBy(() -> assinatura.revogarVip(inicio)).isInstanceOf(RegraException.class);
    }
}
