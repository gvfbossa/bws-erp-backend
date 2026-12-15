package br.com.bossawebsolutions.bwserp.application.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.bossawebsolutions.bwserp.web.exception.ErrosSeguranca;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.Cookie;
import java.time.Clock;
import java.time.Instant;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class AuthCookieFilterTest {

    private final SecretKeySpec key = new SecretKeySpec(new byte[32], "HmacSHA256");
    private final Clock clock = mock(Clock.class);
    private final ErrosSeguranca erros = mock(ErrosSeguranca.class);

    @Test
    void insecureSoPodeSerHabilitadoExplicitamenteParaLoopback() {
        assertThatThrownBy(() -> new AuthCookieFilter(key, clock, erros, "https://app.example.invalid", false))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new AuthCookieFilter(key, clock, erros, "", false))
                .isInstanceOf(IllegalStateException.class);
        when(clock.instant()).thenReturn(Instant.parse("2030-01-01T12:00:00Z"));
        var filter = new AuthCookieFilter(key, clock, erros, "http://localhost:4200", false);
        var response = new MockHttpServletResponse();
        filter.definirRefresh(response, "sintetico");
        filter.emitirCsrf(response, "sintetico");
        assertThat(response.getCookie("bwserp-refresh").isHttpOnly()).isTrue();
        assertThat(response.getCookie("bwserp-refresh").getSecure()).isFalse();
        assertThat(response.getCookie("bwserp-csrf").isHttpOnly()).isTrue();
    }

    @Test
    void tokenExpiradoOuAssinaturaAlteradaMesmoNosDoisCanaisNaoPassa() throws Exception {
        var filter = new AuthCookieFilter(key, clock, erros, "https://app.example.invalid", true);
        Instant agora = Instant.parse("2030-01-01T12:00:00Z");
        when(clock.instant()).thenReturn(agora);
        String token = filter.emitirCsrf(new MockHttpServletResponse(), null);
        var chain = mock(FilterChain.class);
        var response = new MockHttpServletResponse();
        var request = requisicao(token);
        when(clock.instant()).thenReturn(agora.plusSeconds(86400));
        filter.doFilter(request, response, chain);
        verify(erros).handle(any(), any(), any());
        verifyNoInteractions(chain);
        var adulterado = requisicao(token.substring(0, token.lastIndexOf('.') + 1) + "a".repeat(43));
        when(clock.instant()).thenReturn(agora);
        filter.doFilter(adulterado, new MockHttpServletResponse(), chain);
        verifyNoInteractions(chain);
    }

    private MockHttpServletRequest requisicao(String token) {
        var request = new MockHttpServletRequest("POST", "/api/v1/auth/refresh");
        request.addHeader("Origin", "https://app.example.invalid");
        request.addHeader("X-CSRF-TOKEN", token);
        request.setCookies(new Cookie("__Host-bwserp-csrf", token));
        return request;
    }
}
