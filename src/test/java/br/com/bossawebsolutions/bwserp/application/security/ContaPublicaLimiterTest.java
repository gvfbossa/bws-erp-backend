package br.com.bossawebsolutions.bwserp.application.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.bossawebsolutions.bwserp.application.exception.LimiteContaPublicaException;
import java.time.Clock;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class ContaPublicaLimiterTest {

    private final Clock clock = mock(Clock.class);
    private final ContaPublicaLimiter limiter = new ContaPublicaLimiter(clock);

    @Test
    void solicitacaoERedefinicaoTemJanelasIndependentesPorOrigem() {
        String primeira = "192.0.2.1";
        for (int tentativa = 0; tentativa < 10; tentativa++) {
            limiter.verificarSolicitacao(primeira);
            limiter.verificarRedefinicao(primeira);
        }
        assertThatThrownBy(() -> limiter.verificarSolicitacao(primeira))
                .isInstanceOf(LimiteContaPublicaException.class);
        assertThatThrownBy(() -> limiter.verificarRedefinicao(primeira))
                .isInstanceOf(LimiteContaPublicaException.class);
        limiter.verificarCadastro(primeira);
        limiter.verificarSolicitacao("192.0.2.2");
        when(clock.millis()).thenReturn(Duration.ofMinutes(15).toMillis());
        limiter.verificarSolicitacao(primeira);
        limiter.verificarRedefinicao(primeira);
    }

    @Test
    void destinatarioTemJanelaEContaProprias() {
        String email = "sintetico@example.invalid";
        for (int tentativa = 0; tentativa < 3; tentativa++) {
            assertThat(limiter.permiteDestinatario(email)).isTrue();
        }
        when(clock.millis()).thenReturn(Duration.ofMinutes(30).toMillis() - 1);
        assertThat(limiter.permiteDestinatario(email)).isFalse();
        assertThat(limiter.permiteDestinatario("outro@example.invalid")).isTrue();
        when(clock.millis()).thenReturn(Duration.ofMinutes(30).toMillis());
        assertThat(limiter.permiteDestinatario(email)).isTrue();
    }
}
