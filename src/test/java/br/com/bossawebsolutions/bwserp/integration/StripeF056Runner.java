package br.com.bossawebsolutions.bwserp.integration;

import br.com.bossawebsolutions.bwserp.application.support.RelogioVigenciaTeste;
import br.com.bossawebsolutions.bwserp.config.CobrancaStripeJob;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

final class StripeF056Runner {

    static final String SUITES = "PostgresCicloStripeF056IT,PostgresStripeIT,PostgresAssinaturasIT";
    static final String MODO = "BWSERP_F056_INTEGRACAO";
    private static final String CONEXAO = "BWSERP_IT_EXTERNAL_CONFIG";
    private static final Set<String> PERMITIDAS = Set.of(MODO, CONEXAO);
    private static final Set<String> OPCOES_JAVA = Set.of("JAVA_TOOL_OPTIONS", "JDK_JAVA_OPTIONS", "_JAVA_OPTIONS");

    private final RelogioVigenciaTeste vigencia;
    private final CobrancaStripeJob job;

    StripeF056Runner(Clock seguranca, RelogioVigenciaTeste vigencia, CobrancaStripeJob job) {
        if (seguranca == vigencia || !ZoneOffset.UTC.equals(seguranca.getZone())) {
            throw new IllegalStateException("O gate 05.6 requer relógios distintos e segurança em UTC.");
        }
        this.vigencia = vigencia;
        this.job = job;
    }

    void reconciliarEm(Instant instanteConfirmado) {
        vigencia.avancarPara(instanteConfirmado);
        job.reconciliar();
    }

    static void validarConfiguracao() {
        validarConfiguracao(System.getProperty("test"), System.getenv(), System.getProperties().stringPropertyNames());
    }

    static void validarConfiguracao(String suites, Map<String, String> ambiente, Set<String> propriedades) {
        if (!SUITES.equals(suites) || !"simulado".equals(ambiente.get(MODO))
                || !"/integration.properties".equals(ambiente.get(CONEXAO))) {
            throw new IllegalStateException("Execute o gate opt-in 05.6 pelo harness PostgreSQL.");
        }
        if (ambiente.keySet().stream().anyMatch(nome -> (configuracaoExterna(nome) && !PERMITIDAS.contains(nome))
                || OPCOES_JAVA.contains(nome)) || propriedades.stream().anyMatch(StripeF056Runner::configuracaoExterna)) {
            throw new IllegalStateException("O gate 05.6 rejeita configuração externa de aplicação ou provedor.");
        }
    }

    private static boolean configuracaoExterna(String nome) {
        String normalizado = nome.toLowerCase(Locale.ROOT).replace('_', '.');
        return normalizado.startsWith("spring.") || normalizado.startsWith("bwserp.")
                || normalizado.startsWith("stripe.") || normalizado.startsWith("server.");
    }

    static final class Contexto implements ApplicationContextInitializer<ConfigurableApplicationContext> {

        @Override
        public void initialize(ConfigurableApplicationContext contexto) {
            validarConfiguracao();
            var vigencia = new RelogioVigenciaTeste(Instant.now());
            contexto.addBeanFactoryPostProcessor(fabrica -> fabrica.registerSingleton("relogioVigencia", vigencia));
        }
    }
}
