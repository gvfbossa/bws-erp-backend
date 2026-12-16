package br.com.bossawebsolutions.bwserp.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.bossawebsolutions.bwserp.application.service.CheckoutService;
import br.com.bossawebsolutions.bwserp.application.service.CicloStripeService;
import br.com.bossawebsolutions.bwserp.application.service.WebhookStripeService;
import br.com.bossawebsolutions.bwserp.application.support.ClienteStripe;
import br.com.bossawebsolutions.bwserp.application.support.RelogioVigenciaTeste;
import br.com.bossawebsolutions.bwserp.config.CobrancaStripeJob;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StripeF056RunnerTest {

    private static final Map<String, String> AMBIENTE = Map.of(
            StripeF056Runner.MODO, "simulado", "BWSERP_IT_EXTERNAL_CONFIG", "/integration.properties");

    @Test
    void exigeOptInSuiteExataEArquivoMontadoPeloHarness() {
        StripeF056Runner.validarConfiguracao(StripeF056Runner.SUITES, AMBIENTE, Set.of("test"));
        rejeitar("PostgresCicloStripeF056IT", AMBIENTE, Set.of());
        rejeitar(StripeF056Runner.SUITES, Map.of("BWSERP_IT_EXTERNAL_CONFIG", "/integration.properties"), Set.of());
        rejeitar(StripeF056Runner.SUITES, Map.of(StripeF056Runner.MODO, "simulado"), Set.of());
        rejeitar(StripeF056Runner.SUITES, Map.of(StripeF056Runner.MODO, "simulado",
                "BWSERP_IT_EXTERNAL_CONFIG", "/tmp/conexao.properties"), Set.of());
        rejeitar(StripeF056Runner.SUITES, Map.of(StripeF056Runner.MODO, "real",
                "BWSERP_IT_EXTERNAL_CONFIG", "/integration.properties"), Set.of());
    }

    @Test
    void rejeitaConfiguracaoExternaSemConsultarValoresDeCredenciais() {
        for (String nome : Set.of("SPRING_PROFILES_ACTIVE", "SPRING_APPLICATION_JSON", "BWSERP_STRIPE_AMBIENTE",
                "BWSERP_STRIPE_CHAVE", "BWSERP_DB_URL", "STRIPE_API_KEY", "JAVA_TOOL_OPTIONS")) {
            var ambiente = new HashMap<>(AMBIENTE);
            ambiente.put(nome, "valor-sintetico");
            rejeitar(StripeF056Runner.SUITES, ambiente, Set.of());
        }
        for (String nome : Set.of("spring.profiles.active", "spring.datasource.url", "bwserp.stripe.ambiente",
                "bwserp.stripe.chave", "server.address")) {
            rejeitar(StripeF056Runner.SUITES, AMBIENTE, Set.of(nome));
        }
    }

    @Test
    void sincronizaVigenciaAntesDoJobESegurancaContinuaNoInstanteOriginal() {
        Instant inicio = Instant.parse("2027-01-01T12:00:00Z");
        Instant confirmado = Instant.parse("2027-02-01T12:00:00Z");
        Clock seguranca = Clock.fixed(inicio, ZoneOffset.UTC);
        var vigencia = new RelogioVigenciaTeste(inicio);
        var stripe = mock(ClienteStripe.class);
        var webhook = mock(WebhookStripeService.class);
        var ciclo = mock(CicloStripeService.class);
        var empresa = UUID.randomUUID();
        var job = new CobrancaStripeJob(stripe, webhook, mock(CheckoutService.class), ciclo);
        var runner = new StripeF056Runner(seguranca, vigencia, job);
        when(stripe.habilitado()).thenAnswer(chamada -> {
            assertThat(vigencia.instant()).isEqualTo(confirmado);
            assertThat(seguranca.instant()).isEqualTo(inicio);
            return true;
        });
        when(ciclo.pendentes()).thenReturn(List.of(empresa));

        runner.reconciliarEm(confirmado);
        verify(webhook).processarProximo();
        verify(ciclo).reconciliar(empresa);
        assertThatThrownBy(() -> runner.reconciliarEm(inicio)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new StripeF056Runner(vigencia, vigencia, job)).isInstanceOf(IllegalStateException.class);
        verify(stripe, times(1)).habilitado();
    }

    private static void rejeitar(String suites, Map<String, String> ambiente, Set<String> propriedades) {
        assertThatThrownBy(() -> StripeF056Runner.validarConfiguracao(suites, ambiente, propriedades))
                .isInstanceOf(IllegalStateException.class).hasMessageNotContaining("valor-sintetico");
    }
}
