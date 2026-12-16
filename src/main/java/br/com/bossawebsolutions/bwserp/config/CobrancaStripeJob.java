package br.com.bossawebsolutions.bwserp.config;

import br.com.bossawebsolutions.bwserp.application.exception.StripeIndisponivelException;
import br.com.bossawebsolutions.bwserp.application.service.CheckoutService;
import br.com.bossawebsolutions.bwserp.application.service.CicloStripeService;
import br.com.bossawebsolutions.bwserp.application.service.WebhookStripeService;
import br.com.bossawebsolutions.bwserp.application.support.ClienteStripe;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "bwserp.stripe", name = "habilitado", havingValue = "true")
public class CobrancaStripeJob {

    private static final Logger LOG = LoggerFactory.getLogger(CobrancaStripeJob.class);

    private final ClienteStripe stripe;
    private final WebhookStripeService webhook;
    private final CheckoutService checkout;
    private final CicloStripeService ciclo;

    public CobrancaStripeJob(ClienteStripe stripe, WebhookStripeService webhook, CheckoutService checkout,
            CicloStripeService ciclo) {
        this.stripe = stripe;
        this.webhook = webhook;
        this.checkout = checkout;
        this.ciclo = ciclo;
    }

    @Scheduled(fixedDelay = 60_000)
    public void reconciliar() {
        if (!stripe.habilitado()) {
            return;
        }
        try {
            for (int i = 0; i < 20 && webhook.processarProximo(); i++) {
                // O lote limita o trabalho por execução.
            }
            checkout.pendentes().forEach(checkout::reconciliar);
            int falhas = 0;
            for (UUID empresa : ciclo.pendentes()) {
                try {
                    ciclo.reconciliar(empresa);
                } catch (StripeIndisponivelException e) {
                    falhas++;
                }
            }
            if (falhas > 0) {
                LOG.warn("Reconciliações de assinatura reagendadas total={}", falhas);
            }
        } catch (RuntimeException e) {
            LOG.error("Falha inesperada na reconciliação de cobrança eventId={} tipo={}",
                    UUID.randomUUID(), e.getClass().getName());
        }
    }
}
