package br.com.bossawebsolutions.bwserp.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.bossawebsolutions.bwserp.application.support.RelogioVigenciaTeste;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;

class StripeConfigTest {

    private final Clock real = Clock.systemUTC();
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(StripeConfig.class, ConsumidorConfig.class)
            .withBean("clock", Clock.class, () -> real);

    @Test
    void runtimeUsaOMesmoUtcEIgnoraPropriedadesDeSimulacao() {
        runner.withPropertyValues("bwserp.stripe.test-clock=clock_sintetico",
                "bwserp.relogio-vigencia=2027-01-01T12:00:00Z").run(contexto -> {
                    assertThat(contexto).hasNotFailed();
                    var consumidor = contexto.getBean(Consumidor.class);
                    assertThat(consumidor.seguranca()).isSameAs(real);
                    assertThat(consumidor.vigencia()).isSameAs(real);
                    assertThat(consumidor.vigencia().getZone()).isEqualTo(ZoneOffset.UTC);
                });
    }

    @Test
    void substituiApenasOBeanQualificadoNoContextoDeTeste() {
        var inicio = Instant.parse("2027-01-01T12:00:00Z");
        var controlado = new RelogioVigenciaTeste(inicio);
        runner.withInitializer(contexto -> contexto.addBeanFactoryPostProcessor(fabrica ->
                fabrica.registerSingleton("relogioVigencia", controlado))).run(contexto -> {
                    assertThat(contexto).hasNotFailed();
                    var consumidor = contexto.getBean(Consumidor.class);
                    assertThat(consumidor.seguranca()).isSameAs(real);
                    assertThat(consumidor.vigencia()).isSameAs(controlado);
                    controlado.avancarPara(inicio.plusSeconds(600));
                    assertThat(consumidor.vigencia().instant()).isEqualTo(inicio.plusSeconds(600));
                    assertThatThrownBy(() -> controlado.avancarPara(inicio)).isInstanceOf(IllegalArgumentException.class);
                });
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ConsumidorConfig {

        @Bean
        Consumidor consumidor(Clock clock, @Qualifier("relogioVigencia") Clock vigencia) {
            return new Consumidor(clock, vigencia);
        }
    }

    record Consumidor(Clock seguranca, Clock vigencia) {
    }
}
