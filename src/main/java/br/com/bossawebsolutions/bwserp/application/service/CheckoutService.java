package br.com.bossawebsolutions.bwserp.application.service;

import br.com.bossawebsolutions.bwserp.application.dto.AssinaturaDto;
import br.com.bossawebsolutions.bwserp.application.dto.StripeDados;
import br.com.bossawebsolutions.bwserp.application.exception.StripeIndisponivelException;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.support.ClienteStripe;
import br.com.bossawebsolutions.bwserp.domain.entity.Assinatura;
import br.com.bossawebsolutions.bwserp.domain.entity.TentativaCheckout;
import br.com.bossawebsolutions.bwserp.domain.enums.EstadoCheckout;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.AssinaturaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.TentativaCheckoutRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class CheckoutService {

    private static final List<EstadoCheckout> EM_ANDAMENTO = List.of(EstadoCheckout.ABERTA, EstadoCheckout.INCERTA);

    private final AssinaturaRepository assinaturas;
    private final TentativaCheckoutRepository tentativas;
    private final PlataformaService plataforma;
    private final ClienteStripe stripe;
    private final Clock clock;
    private final Clock relogioVigencia;
    private final TransactionTemplate tx;

    public CheckoutService(AssinaturaRepository assinaturas, TentativaCheckoutRepository tentativas,
            PlataformaService plataforma, ClienteStripe stripe, Clock clock,
            @Qualifier("relogioVigencia") Clock relogioVigencia, PlatformTransactionManager transacoes) {
        this.assinaturas = assinaturas;
        this.tentativas = tentativas;
        this.plataforma = plataforma;
        this.stripe = stripe;
        this.clock = clock;
        this.relogioVigencia = relogioVigencia;
        this.tx = new TransactionTemplate(transacoes);
    }

    public AssinaturaDto.Checkout contratar(Operador operador) {
        operador.exigirAdmin();
        exigirHabilitado();
        Reserva reserva = tx.execute(status -> reservar(operador.empresaId(), true));
        return reserva == null ? null : executar(reserva, true);
    }

    public AssinaturaDto.Portal portal(Operador operador) {
        operador.exigirAdmin();
        exigirHabilitado();
        var assinatura = assinaturas.findByEmpresaId(operador.empresaId()).orElseThrow(RegraException::ausente);
        if (!assinatura.permitePortal() || !Objects.equals(assinatura.getStripeModoLive(), stripe.live())) {
            throw RegraException.conflito("PORTAL_INDISPONIVEL", "A assinatura atual não permite o acesso ao Portal.");
        }
        return new AssinaturaDto.Portal(stripe.criarPortal(operador.empresaId(), assinatura.getStripeCustomerId()));
    }

    public List<UUID> pendentes() {
        return tentativas.empresasParaReconciliar(stripe.live(), clock.instant());
    }

    public void reconciliar(UUID empresa) {
        Reserva reserva = tx.execute(status -> reservar(empresa, false));
        if (reserva != null) {
            executar(reserva, false);
        }
    }

    public boolean reconciliarEvento(String id) {
        StripeDados.Sessao sessao = stripe.consultarSessao(id, null);
        if (sessao == null) {
            return true;
        }
        return Boolean.TRUE.equals(tx.execute(status -> {
            var assinatura = assinaturas.bloquear(sessao.empresa()).orElse(null);
            var tentativa = tentativas.findByIdAndAssinaturaEmpresaId(sessao.tentativa(), sessao.empresa())
                    .orElse(null);
            if (assinatura == null || tentativa == null) {
                return false;
            }
            if (tentativa.getEstado() == EstadoCheckout.ENCERRADA) {
                return id.equals(tentativa.getStripeSessionId());
            }
            if (tentativa.emProcessamento(clock.instant()) || assinatura.getStripeCustomerId() == null) {
                return false;
            }
            return aplicarSessao(assinatura, tentativa, sessao);
        }));
    }

    private Reserva reservar(UUID empresaId, boolean solicitada) {
        var assinatura = assinaturas.bloquear(empresaId).orElseThrow(RegraException::ausente);
        Instant agora = clock.instant();
        Instant vigencia = relogioVigencia.instant();
        if (!assinatura.permiteCheckout(vigencia)
                || (assinatura.getStripeModoLive() != null && assinatura.getStripeModoLive() != stripe.live())) {
            if (solicitada) {
                throw RegraException.conflito("CHECKOUT_INCOMPATIVEL", "A assinatura atual impede a contratação.");
            }
            return null;
        }

        var tentativa = tentativas.findByAssinaturaIdAndEstadoIn(assinatura.getId(), EM_ANDAMENTO).orElse(null);
        boolean nova = tentativa == null;
        if (nova) {
            if (!solicitada) {
                return null;
            }
            plataforma.registrarExpiracao(assinatura, vigencia);
            assinatura.iniciarContratacao(vigencia);
            tentativa = tentativas.save(new TentativaCheckout(assinatura, agora, stripe.live(), stripe.preco()));
        }
        if (tentativa.emProcessamento(agora) || !Objects.equals(tentativa.getStripeModoLive(), stripe.live())) {
            return null;
        }
        return new Reserva(empresaId, tentativa.getId(), tentativa.reservar(agora), tentativa.getChaveIdempotencia(),
                tentativa.getIniciadaEm(), tentativa.getStripeSessionId(), tentativa.getStripePriceId(),
                assinatura.getStripeCustomerId(), nova);
    }

    private AssinaturaDto.Checkout executar(Reserva reserva, boolean solicitada) {
        boolean criar = solicitada && clock.instant().isBefore(reserva.iniciada().plus(Duration.ofHours(22)));
        if (criar && reserva.sessao() == null) {
            try {
                stripe.verificarPreco(reserva.preco());
            } catch (StripeIndisponivelException e) {
                if (reserva.nova()) {
                    encerrarSemMutacaoExterna(reserva);
                    throw e;
                }
                reagendar(reserva);
                return null;
            }
        }

        try {
            String cliente = reserva.cliente();
            if (cliente == null) {
                if (criar) {
                    cliente = stripe.criarCliente(reserva.empresa(), reserva.chave() + "-customer");
                } else {
                    cliente = stripe.recuperarCliente(reserva.empresa());
                }
                if (cliente == null || !vincularCliente(reserva, cliente)) {
                    reagendar(reserva);
                    return null;
                }
            }

            StripeDados.Sessao sessao;
            if (reserva.sessao() != null) {
                sessao = stripe.consultarSessao(reserva.sessao(), reserva.preco());
            } else if (criar && clock.instant().isBefore(reserva.iniciada().plus(Duration.ofHours(22)))) {
                sessao = stripe.criarSessao(reserva.tentativa(), reserva.empresa(), cliente, reserva.preco(),
                        reserva.chave() + "-session", reserva.iniciada().plus(Duration.ofHours(23)));
            } else {
                sessao = stripe.recuperarSessao(cliente, reserva.tentativa(), reserva.preco());
            }
            if (sessao != null) {
                return aplicarSessaoReservada(reserva, sessao);
            }
        } catch (StripeIndisponivelException e) {
            reagendar(reserva);
            return null;
        }
        reagendar(reserva);
        return null;
    }

    private boolean vincularCliente(Reserva reserva, String cliente) {
        return Boolean.TRUE.equals(tx.execute(status -> {
            var assinatura = assinaturas.bloquear(reserva.empresa()).orElseThrow(RegraException::ausente);
            var tentativa = tentativas.findById(reserva.tentativa()).orElseThrow(RegraException::ausente);
            if (!tentativa.temReserva(reserva.token())) {
                return false;
            }
            assinatura.vincularClienteStripe(cliente, stripe.live());
            return true;
        }));
    }

    private AssinaturaDto.Checkout aplicarSessaoReservada(Reserva reserva, StripeDados.Sessao sessao) {
        return tx.execute(status -> {
            var assinatura = assinaturas.bloquear(reserva.empresa()).orElseThrow(RegraException::ausente);
            var tentativa = tentativas.findById(reserva.tentativa()).orElseThrow(RegraException::ausente);
            if (!tentativa.temReserva(reserva.token()) || !aplicarSessao(assinatura, tentativa, sessao)) {
                return null;
            }
            return "open".equals(sessao.estado()) && sessao.expiraEm().isAfter(clock.instant())
                    ? new AssinaturaDto.Checkout(sessao.url(), sessao.expiraEm()) : null;
        });
    }

    private boolean aplicarSessao(Assinatura assinatura, TentativaCheckout tentativa, StripeDados.Sessao sessao) {
        Instant agora = clock.instant();
        Instant vigencia = relogioVigencia.instant();
        if (!assinatura.permiteCheckout(vigencia) || !Objects.equals(tentativa.getStripeModoLive(), stripe.live())
                || !Objects.equals(assinatura.getStripeModoLive(), stripe.live())
                || !tentativa.getId().equals(sessao.tentativa()) || !assinatura.getEmpresa().getId().equals(sessao.empresa())
                || !Objects.equals(assinatura.getStripeCustomerId(), sessao.cliente())
                || !Objects.equals(tentativa.getStripePriceId(), sessao.preco())
                || (tentativa.getStripeSessionId() != null && !tentativa.getStripeSessionId().equals(sessao.id()))) {
            tentativa.reagendar(agora);
            return false;
        }
        switch (sessao.estado()) {
            case "open" -> tentativa.registrarSessao(sessao.id(), sessao.expiraEm(), agora);
            case "expired" -> {
                if (sessao.assinatura() != null) {
                    assinatura.vincularAssinaturaStripe(sessao.assinatura(), sessao.preco(), vigencia);
                }
                tentativa.encerrar(sessao.id(), sessao.assinatura(), sessao.expiraEm());
            }
            case "complete" -> {
                if (sessao.assinatura() == null) {
                    tentativa.reagendar(agora);
                    return false;
                }
                assinatura.vincularAssinaturaStripe(sessao.assinatura(), sessao.preco(), vigencia);
                tentativa.encerrar(sessao.id(), sessao.assinatura(), sessao.expiraEm());
            }
            default -> {
                tentativa.reagendar(agora);
                return false;
            }
        }
        return true;
    }

    private void encerrarSemMutacaoExterna(Reserva reserva) {
        tx.executeWithoutResult(status -> {
            assinaturas.bloquear(reserva.empresa()).orElseThrow(RegraException::ausente);
            tentativas.findById(reserva.tentativa()).filter(t -> t.temReserva(reserva.token()))
                    .ifPresent(t -> t.encerrar(null, null, null));
        });
    }

    private void reagendar(Reserva reserva) {
        tx.executeWithoutResult(status -> {
            assinaturas.bloquear(reserva.empresa()).orElseThrow(RegraException::ausente);
            tentativas.findById(reserva.tentativa()).filter(t -> t.temReserva(reserva.token()))
                    .ifPresent(t -> t.reagendar(clock.instant()));
        });
    }

    private void exigirHabilitado() {
        if (!stripe.habilitado()) {
            throw new StripeIndisponivelException();
        }
    }

    private record Reserva(UUID empresa, UUID tentativa, UUID token, String chave, Instant iniciada, String sessao,
            String preco, String cliente, boolean nova) {
    }
}
