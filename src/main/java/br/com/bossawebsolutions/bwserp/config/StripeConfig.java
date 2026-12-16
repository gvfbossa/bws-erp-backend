package br.com.bossawebsolutions.bwserp.config;

import br.com.bossawebsolutions.bwserp.application.support.DiagnosticoCheckout;
import com.stripe.StripeClient;
import java.net.URI;
import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(StripeConfig.Propriedades.class)
public class StripeConfig {

    @Bean(defaultCandidate = false)
    Clock relogioVigencia(Clock clock) {
        return clock;
    }

    @Bean
    @ConditionalOnProperty(prefix = "bwserp.stripe", name = "habilitado", havingValue = "true")
    StripeClient stripeSdk(Propriedades propriedades, JsonMapper json) {
        var builder = StripeClient.builder()
                .setApiKey(propriedades.chave())
                .setConnectTimeout(propriedades.timeoutConexaoMs())
                .setReadTimeout(propriedades.timeoutLeituraMs())
                .setMaxNetworkRetries(0);
        if (!propriedades.live() && DiagnosticoCheckout.habilitado()) {
            builder.setHttpClient(DiagnosticoCheckout.transporte(json));
        }
        return builder.build();
    }

    @ConfigurationProperties("bwserp.stripe")
    public record Propriedades(boolean habilitado, String ambiente, String chave, String segredoWebhook,
            String preco, String configuracaoPortal, String urlSucesso, String urlCancelamento, String urlPortal,
            String urlElements, int timeoutConexaoMs, int timeoutLeituraMs) {

        public Propriedades {
            if (habilitado) {
                boolean live = "producao".equals(ambiente);
                String modo = live ? "live" : "test";
                if ((!live && !"teste".equals(ambiente))
                        || !formato(chave, "(?:sk|rk)_" + modo + "_[A-Za-z0-9]+")
                        || !formato(segredoWebhook, "whsec_[A-Za-z0-9]+")
                        || !formato(preco, "price_[A-Za-z0-9]+")
                        || !formato(configuracaoPortal, "bpc_[A-Za-z0-9]+")
                        || !urlValida(urlSucesso) || !urlValida(urlCancelamento) || !urlValida(urlPortal)
                        || (urlElements != null && !urlElements.isBlank() && !urlValida(urlElements))
                        || timeoutConexaoMs < 100 || timeoutConexaoMs > 10000
                        || timeoutLeituraMs < 100 || timeoutLeituraMs > 10000) {
                    throw new IllegalStateException("Configuração de cobrança Stripe inválida.");
                }
            }
        }

        public boolean live() {
            return "producao".equals(ambiente);
        }

        @Override
        public String toString() {
            return "StripeConfig.Propriedades";
        }

        private static boolean formato(String valor, String formato) {
            return valor != null && valor.matches(formato);
        }

        private static boolean urlValida(String valor) {
            try {
                URI url = URI.create(valor);
                return "https".equals(url.getScheme()) && url.getHost() != null
                        && url.getUserInfo() == null && url.getFragment() == null;
            } catch (IllegalArgumentException | NullPointerException e) {
                return false;
            }
        }
    }
}
