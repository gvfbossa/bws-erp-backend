package br.com.bossawebsolutions.bwserp.domain.entity;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SessaoTest {

    private final Instant agora = Instant.parse("2026-12-15T12:00:00Z");

    @Test
    void inatividadeExpiraSemToleranciaEAtividadeNaoEstendeTeto() {
        var sessao = new Sessao(ID_INICIAL, UUID.randomUUID(), agora);
        assertThat(sessao.valida(agora.plusSeconds(8 * 3600 - 1))).isTrue();
        assertThat(sessao.valida(agora.plusSeconds(8 * 3600))).isFalse();
        for (int hora : new int[] {7, 14, 21}) {
            sessao.registrarAtividade(agora.plusSeconds(hora * 3600));
        }
        assertThat(sessao.valida(agora.plusSeconds(24 * 3600 - 1))).isTrue();
        assertThat(sessao.valida(agora.plusSeconds(24 * 3600))).isFalse();
        assertThatThrownBy(() -> sessao.rotacionar(agora.plusSeconds(24 * 3600)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(sessao.getGeracao()).isZero();
    }

    @Test
    void sucessoraPreservaOrigemDoPrazoERegistraAtividadeDaTroca() {
        var sessao = Sessao.comercial(ID_INICIAL, UUID.randomUUID(), agora, 2);
        sessao.registrarAtividade(agora.plusSeconds(7 * 3600));
        var sucessora = sessao.substituir(agora.plusSeconds(10 * 3600));

        assertThat(sucessora.getId()).isNotEqualTo(sessao.getId());
        assertThat(sucessora.getCreatedAt()).isEqualTo(sessao.getCreatedAt());
        assertThat(sucessora.getExpiraEm()).isEqualTo(sessao.getExpiraEm());
        assertThat(sucessora.correspondeAoAcesso(false, 2)).isTrue();
        assertThat(sucessora.valida(agora.plusSeconds(18 * 3600 - 1))).isTrue();
        assertThat(sucessora.valida(agora.plusSeconds(18 * 3600))).isFalse();
    }

    @Test
    void revogacaoIrreversivelENaoAlteraPrimeiroInstante() {
        var sessao = new Sessao(ID_INICIAL, UUID.randomUUID(), agora);
        sessao.rotacionar(agora.plusSeconds(1));
        assertThat(sessao.getGeracao()).isEqualTo(1);
        sessao.revogar(agora.plusSeconds(2));
        sessao.revogar(agora.plusSeconds(3));
        assertThat(sessao.getRevogadaEm()).isEqualTo(agora.plusSeconds(2));
        assertThat(sessao.valida(agora.plusSeconds(4))).isFalse();
        assertThatThrownBy(() -> sessao.registrarAtividade(agora.plusSeconds(4)))
                .isInstanceOf(IllegalStateException.class);
    }
}
