import br.com.bossawebsolutions.bwserp.BwserpApplication;
import br.com.bossawebsolutions.bwserp.config.StripeConfig.Propriedades;
import com.stripe.StripeClient;
import org.springframework.boot.SpringApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

public class StripeSimulado {

    public static void main(String[] args) {
        new SpringApplication(BwserpApplication.class, StripeLocal.class).run(args);
    }

    @Configuration(proxyBeanMethods = false)
    static class StripeLocal {

        @Bean
        @Primary
        StripeClient sdkSimulado(Propriedades propriedades) {
            String origem = System.getenv("BWSERP_F058D_STRIPE_LOCAL");
            if (origem == null || !origem.matches("http://127[.]0[.]0[.]1:[0-9]{4,5}")
                    || !"sk_test_Sintetica".equals(propriedades.chave())
                    || !propriedades.habilitado() || propriedades.live()) {
                throw new IllegalStateException("Simulador exige configuração sintética local.");
            }
            return StripeClient.builder()
                    .setApiKey(propriedades.chave())
                    .setApiBase(origem)
                    .setConnectTimeout(propriedades.timeoutConexaoMs())
                    .setReadTimeout(propriedades.timeoutLeituraMs())
                    .setMaxNetworkRetries(0)
                    .build();
        }
    }
}
