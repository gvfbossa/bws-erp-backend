package br.com.bossawebsolutions.bwserp.application.service;

import br.com.bossawebsolutions.bwserp.application.exception.StripeIndisponivelException;
import br.com.bossawebsolutions.bwserp.application.support.ClienteStripe;
import br.com.bossawebsolutions.bwserp.domain.repository.EventoStripeRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.EventoStripeRepository.Trabalho;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

@Service
public class WebhookStripeService {

    private static final Logger LOG = LoggerFactory.getLogger(WebhookStripeService.class);

    private final ClienteStripe stripe;
    private final EventoStripeRepository eventos;
    private final CheckoutService checkout;
    private final CicloStripeService ciclo;
    private final Clock clock;

    public WebhookStripeService(ClienteStripe stripe, EventoStripeRepository eventos, CheckoutService checkout,
            CicloStripeService ciclo, Clock clock) {
        this.stripe = stripe;
        this.eventos = eventos;
        this.checkout = checkout;
        this.ciclo = ciclo;
        this.clock = clock;
    }

    public void receber(byte[] corpo, String assinatura) {
        if (!stripe.habilitado()) {
            throw new StripeIndisponivelException();
        }
        var evento = stripe.verificarEvento(corpo, assinatura);
        if (evento != null) {
            try {
                eventos.registrar(stripe.live(), evento.id(), evento.tipo(), evento.objetoId(), clock.instant());
            } catch (DataAccessException e) {
                // A Stripe deve reenviar quando a confirmação durável falhar.
                throw new StripeIndisponivelException();
            }
        }
    }

    public boolean processarProximo() {
        Instant agora = clock.instant();
        var reservado = eventos.reservar(stripe.live(), agora, agora.plus(Duration.ofMinutes(2)));
        if (reservado.isEmpty()) {
            return false;
        }
        Trabalho trabalho = reservado.get();
        try {
            boolean concluido = trabalho.tipo().startsWith("checkout.")
                    ? checkout.reconciliarEvento(trabalho.objeto())
                    : ciclo.reconciliarEvento(trabalho.tipo(), trabalho.objeto());
            if (concluido) {
                eventos.concluir(stripe.live(), trabalho, clock.instant());
                return true;
            }
        } catch (StripeIndisponivelException e) {
            // O trabalho será reconsultado sem reter payload ou mensagem externa.
        }
        int minutos = 1 << Math.min(6, trabalho.tentativas() - 1);
        eventos.reagendar(stripe.live(), trabalho, clock.instant().plus(Duration.ofMinutes(minutos)));
        if (trabalho.tentativas() == 8) {
            LOG.warn("Evento de cobrança ainda pendente após {} tentativas", trabalho.tentativas());
        }
        return true;
    }
}
