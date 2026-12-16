package br.com.bossawebsolutions.bwserp.application.service;

import br.com.bossawebsolutions.bwserp.application.dto.StripeDados;
import br.com.bossawebsolutions.bwserp.application.exception.StripeIndisponivelException;
import br.com.bossawebsolutions.bwserp.application.support.ClienteStripe;
import br.com.bossawebsolutions.bwserp.domain.entity.Assinatura;
import br.com.bossawebsolutions.bwserp.domain.enums.ModalidadeAssinatura;
import br.com.bossawebsolutions.bwserp.domain.repository.AssinaturaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.TentativaCheckoutRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class CicloStripeService {

    private final AssinaturaRepository assinaturas;
    private final TentativaCheckoutRepository tentativas;
    private final ClienteStripe stripe;
    private final Clock clock;
    private final TransactionTemplate tx;

    public CicloStripeService(AssinaturaRepository assinaturas, TentativaCheckoutRepository tentativas,
            ClienteStripe stripe, @Qualifier("relogioVigencia") Clock clock,
            PlatformTransactionManager transacoes) {
        this.assinaturas = assinaturas;
        this.tentativas = tentativas;
        this.stripe = stripe;
        this.clock = clock;
        this.tx = new TransactionTemplate(transacoes);
    }

    public boolean reconciliarEvento(String tipo, String objeto) {
        String id = tipo.startsWith("invoice.") ? stripe.assinaturaDaFatura(objeto) : objeto;
        if (id == null) {
            return true;
        }
        var empresa = assinaturas.localizarEmpresaStripe(id);
        if (empresa.isPresent()) {
            return reconciliar(empresa.get(), id);
        }
        var remota = stripe.consultarAssinatura(id);
        if (remota == null) {
            return true;
        }
        // A correlação pode ter sido confirmada durante a consulta remota.
        return assinaturas.localizarEmpresaStripe(id).map(tenant -> reconciliar(tenant, id))
                .orElseGet(() -> tentativas.existsByStripeSubscriptionIdAndAssinaturaEmpresaId(id, remota.empresa()));
    }

    public List<UUID> pendentes() {
        return assinaturas.empresasParaReconciliarStripe(stripe.live(), clock.instant());
    }

    public void reconciliar(UUID empresa) {
        reconciliar(empresa, null);
    }

    private boolean reconciliar(UUID empresa, String esperada) {
        var local = assinaturas.findByEmpresaId(empresa).orElse(null);
        if (!vigente(local, esperada)) {
            return true;
        }
        String id = local.getStripeSubscriptionId();
        long revisao = local.getRevisaoStripe();
        try {
            StripeDados.Assinatura remota = stripe.consultarAssinatura(id);
            if (remota == null || !empresa.equals(remota.empresa()) || !id.equals(remota.id())
                    || !Objects.equals(local.getStripeCustomerId(), remota.cliente())
                    || !Objects.equals(local.getStripePriceId(), remota.preco())
                    || !tentativas.findByIdAndAssinaturaEmpresaId(remota.tentativa(), empresa)
                            .map(t -> id.equals(t.getStripeSubscriptionId())).orElse(false)) {
                throw new StripeIndisponivelException();
            }
            var ciclo = stripe.consultarCiclo(remota, clock.instant(), local.getPagoAte());
            return Boolean.TRUE.equals(tx.execute(status -> {
                var atual = assinaturas.bloquear(empresa).orElse(null);
                if (!vigente(atual, id)) {
                    return true;
                }
                if (atual.getRevisaoStripe() != revisao) {
                    return false;
                }
                Instant agora = clock.instant();
                var cobertura = ciclo.cobertura();
                atual.aplicarCicloStripe(cobertura == null ? null : cobertura.fatura(),
                        cobertura == null ? null : cobertura.fim(), ciclo.inadimplente(),
                        remota.cancelamento(), remota.encerramento(), remota.encerradaPorInadimplencia(), agora);
                return true;
            }));
        } catch (StripeIndisponivelException e) {
            tx.executeWithoutResult(status -> assinaturas.bloquear(empresa)
                    .filter(a -> vigente(a, id) && a.getRevisaoStripe() == revisao)
                    .ifPresent(a -> a.adiarConsultaStripe(clock.instant())));
            throw e;
        }
    }

    private boolean vigente(Assinatura local, String esperada) {
        return local != null && local.getModalidade() == ModalidadeAssinatura.COMERCIAL && !local.isStripeTerminal()
                && local.getStripeSubscriptionId() != null && Objects.equals(local.getStripeModoLive(), stripe.live())
                && (esperada == null || esperada.equals(local.getStripeSubscriptionId()));
    }
}
