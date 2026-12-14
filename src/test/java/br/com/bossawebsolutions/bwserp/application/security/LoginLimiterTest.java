package br.com.bossawebsolutions.bwserp.application.security;

import static org.assertj.core.api.Assertions.*;
import br.com.bossawebsolutions.bwserp.application.exception.LimiteLoginException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class LoginLimiterTest {

    Clock clock = Clock.fixed(Instant.parse("2026-11-27T12:00:00Z"), ZoneOffset.UTC);

    @Test
    void limitaTentativasPorIp() {
        var limiter = new LoginLimiter(clock);
        for (int i = 0; i < 10; i++) {
            limiter.verificar("192.0.2.1");
        }
        assertThatThrownBy(() -> limiter.verificar("192.0.2.1")).isInstanceOf(LimiteLoginException.class);
        limiter.verificar("192.0.2.2");
    }

    @Test
    void renovaJanelaSomenteAposSessentaSegundos() {
        var relogio = Mockito.mock(Clock.class);
        var agora = new AtomicLong(0);
        Mockito.when(relogio.millis()).thenAnswer(i -> agora.get());
        var limiter = new LoginLimiter(relogio);
        for (int i = 0; i < 10; i++) {
            limiter.verificar("192.0.2.1");
        }
        agora.set(59999);
        assertThatThrownBy(() -> limiter.verificar("192.0.2.1")).isInstanceOf(LimiteLoginException.class);
        agora.set(60000);
        for (int i = 0; i < 10; i++) {
            limiter.verificar("192.0.2.1");
        }
        assertThatThrownBy(() -> limiter.verificar("192.0.2.1")).isInstanceOf(LimiteLoginException.class);
    }

    @Test
    void respeitaCapacidadeSemRemoverJanelasAtivasERecuperaAposExpiracao() {
        var relogio = Mockito.mock(Clock.class);
        var agora = new AtomicLong(0);
        Mockito.when(relogio.millis()).thenAnswer(i -> agora.get());
        var limiter = new LoginLimiter(relogio);
        for (int i = 0; i < 10000; i++) {
            limiter.verificar("ip-sintetico-" + i);
        }
        assertThatThrownBy(() -> limiter.verificar("ip-sintetico-extra")).isInstanceOf(LimiteLoginException.class);
        // Um IP já contabilizado ainda usa suas dez tentativas, sem expulsar outro IP.
        for (int i = 1; i < 10; i++) {
            limiter.verificar("ip-sintetico-0");
        }
        assertThatThrownBy(() -> limiter.verificar("ip-sintetico-0")).isInstanceOf(LimiteLoginException.class);
        agora.set(60000);
        assertThatCode(() -> limiter.verificar("ip-sintetico-extra")).doesNotThrowAnyException();
        assertThatCode(() -> limiter.verificar("ip-sintetico-0")).doesNotThrowAnyException();
    }
}
