package br.com.bossawebsolutions.bwserp.application.service;

import br.com.bossawebsolutions.bwserp.application.dto.AcaoContratacao;
import br.com.bossawebsolutions.bwserp.application.dto.AssinaturaDto;
import br.com.bossawebsolutions.bwserp.application.dto.ContratacaoDto;
import br.com.bossawebsolutions.bwserp.application.dto.EstadoContratacao;
import br.com.bossawebsolutions.bwserp.application.dto.StripeDados;
import br.com.bossawebsolutions.bwserp.application.exception.StripeIndisponivelException;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.support.ClienteStripe;
import br.com.bossawebsolutions.bwserp.domain.entity.Assinatura;
import br.com.bossawebsolutions.bwserp.domain.entity.TentativaCheckout;
import br.com.bossawebsolutions.bwserp.domain.enums.EstadoCheckout;
import br.com.bossawebsolutions.bwserp.domain.enums.ModoCheckout;
import br.com.bossawebsolutions.bwserp.domain.enums.SituacaoAssinatura;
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
    private final AuthService auth;
    private final Clock clock;
    private final Clock relogioVigencia;
    private final TransactionTemplate tx;

    public CheckoutService(AssinaturaRepository assinaturas, TentativaCheckoutRepository tentativas,
            PlataformaService plataforma, ClienteStripe stripe, AuthService auth, Clock clock,
            @Qualifier("relogioVigencia") Clock relogioVigencia, PlatformTransactionManager transacoes) {
        this.assinaturas = assinaturas;
        this.tentativas = tentativas;
        this.plataforma = plataforma;
        this.stripe = stripe;
        this.auth = auth;
        this.clock = clock;
        this.relogioVigencia = relogioVigencia;
        this.tx = new TransactionTemplate(transacoes);
    }

    public AssinaturaDto.Checkout contratar(Operador operador) {
        operador.exigirAdmin();
        exigirHabilitado();
        Reserva reserva = tx.execute(status -> reservar(bloquearAssinatura(operador.empresaId()), ModoCheckout.HOSPEDADO));
        var sessao = reserva == null ? null : executar(reserva, true);
        return sessao == null ? null : new AssinaturaDto.Checkout(sessao.url(), sessao.expiraEm());
    }

    public ContratacaoDto.Checkout contratarElements(String token, UUID fluxo) {
        Reserva reserva = tx.execute(status -> {
            var assinatura = auth.assinaturaDaContratacao(token, fluxo);
            exigirHabilitado();
            if (assinatura.getStripeSubscriptionId() != null && !assinatura.isStripeTerminal()
                    && Objects.equals(assinatura.getStripeModoLive(), stripe.live())
                    && assinatura.situacaoEm(relogioVigencia.instant()) == SituacaoAssinatura.PENDENTE_PAGAMENTO) {
                return null;
            }
            return reservar(assinatura, ModoCheckout.ELEMENTS);
        });
        var sessao = reserva == null ? null : executar(reserva, true);
        if (sessao == null) {
            return null;
        }
        // A chamada ao provedor acontece sem locks. Revalidar antes de entregar a credencial da Stripe.
        return tx.execute(status -> {
            var assinatura = auth.assinaturaDaContratacao(token, fluxo);
            if (!assinatura.permiteCheckout(relogioVigencia.instant())
                    || !sessao.expiraEm().isAfter(clock.instant())) {
                return null;
            }
            return tentativas.findByIdAndAssinaturaEmpresaId(sessao.tentativa(), assinatura.getEmpresa().getId())
                    .filter(t -> t.abertaEm(clock.instant()) && sessao.id().equals(t.getStripeSessionId()))
                    .map(t -> new ContratacaoDto.Checkout(sessao.clientSecret(), sessao.expiraEm())).orElse(null);
        });
    }

    public ContratacaoDto.Andamento consultarContratacao(String token, UUID fluxo) {
        return tx.execute(status -> andamento(auth.assinaturaDaContratacao(token, fluxo)));
    }

    private ContratacaoDto.Andamento andamento(Assinatura assinatura) {
        Instant vigencia = relogioVigencia.instant();
        if (assinatura.elegivel(vigencia)) {
            return andamento(EstadoContratacao.APROVADA, AcaoContratacao.CONCLUIR_ACESSO);
        }
        if (!stripe.habilitado()
                || (assinatura.getStripeModoLive() != null && assinatura.getStripeModoLive() != stripe.live())) {
            return andamento(EstadoContratacao.INDISPONIVEL);
        }
        if (!assinatura.permiteCheckout(vigencia)) {
            return assinatura.permitePortal()
                    ? andamento(EstadoContratacao.PROCESSANDO, AcaoContratacao.USAR_PORTAL)
                    : andamento(EstadoContratacao.INDISPONIVEL);
        }
        var tentativa = tentativas.findByAssinaturaIdAndEstadoIn(assinatura.getId(), EM_ANDAMENTO).orElse(null);
        if (tentativa != null && !Objects.equals(tentativa.getStripeModoLive(), stripe.live())) {
            return andamento(EstadoContratacao.INDISPONIVEL);
        }
        if (tentativa != null && tentativa.getModoCheckout() == ModoCheckout.HOSPEDADO) {
            return andamento(EstadoContratacao.CHECKOUT_HOSPEDADO, AcaoContratacao.RETOMAR_CHECKOUT_HOSPEDADO);
        }
        if (!stripe.elementsHabilitado()) {
            return andamento(EstadoContratacao.INDISPONIVEL);
        }
        if (tentativa == null) {
            return andamento(EstadoContratacao.DISPONIVEL, AcaoContratacao.INICIAR_CHECKOUT);
        }
        if (tentativa.abertaEm(clock.instant())) {
            return andamento(EstadoContratacao.CHECKOUT_ABERTO, AcaoContratacao.RETOMAR_CHECKOUT);
        }
        return andamento(EstadoContratacao.PROCESSANDO, AcaoContratacao.RECUPERAR_CHECKOUT);
    }

    private static ContratacaoDto.Andamento andamento(EstadoContratacao estado, AcaoContratacao... acoes) {
        return new ContratacaoDto.Andamento(estado, List.of(acoes));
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
        Reserva reserva = tx.execute(status -> reservar(bloquearAssinatura(empresa), null));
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
                return id.equals(tentativa.getStripeSessionId()) && tentativa.getModoCheckout() == sessao.modo();
            }
            if (tentativa.emProcessamento(clock.instant()) || assinatura.getStripeCustomerId() == null) {
                return false;
            }
            return aplicarSessao(assinatura, tentativa, sessao);
        }));
    }

    private Assinatura bloquearAssinatura(UUID empresaId) {
        return assinaturas.bloquear(empresaId).orElseThrow(RegraException::ausente);
    }

    private Reserva reservar(Assinatura assinatura, ModoCheckout modoSolicitado) {
        boolean solicitada = modoSolicitado != null;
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
        if (solicitada && !nova && tentativa.getModoCheckout() != modoSolicitado) {
            String codigo = tentativa.getModoCheckout() == ModoCheckout.HOSPEDADO
                    ? "CHECKOUT_HOSPEDADO_EM_ANDAMENTO" : "CHECKOUT_ELEMENTS_EM_ANDAMENTO";
            throw RegraException.conflito(codigo, "Existe uma tentativa de Checkout em outro modo.");
        }
        if (modoSolicitado == ModoCheckout.ELEMENTS && !stripe.elementsHabilitado()) {
            throw new StripeIndisponivelException();
        }
        if (nova) {
            if (!solicitada) {
                return null;
            }
            plataforma.registrarExpiracao(assinatura, vigencia);
            assinatura.iniciarContratacao(vigencia);
            tentativa = tentativas.save(new TentativaCheckout(
                    assinatura, agora, stripe.live(), stripe.preco(), modoSolicitado));
        }
        if (tentativa.emProcessamento(agora) || !Objects.equals(tentativa.getStripeModoLive(), stripe.live())) {
            return null;
        }
        return new Reserva(assinatura.getEmpresa().getId(), tentativa.getId(), tentativa.reservar(agora),
                tentativa.getChaveIdempotencia(), tentativa.getIniciadaEm(),
                tentativa.getStripeSessionId(), tentativa.getStripePriceId(),
                assinatura.getStripeCustomerId(), nova, tentativa.getModoCheckout());
    }

    private StripeDados.Sessao executar(Reserva reserva, boolean solicitada) {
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
                sessao = criarSessao(reserva, cliente);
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

    private StripeDados.Sessao criarSessao(Reserva reserva, String cliente) {
        Instant expiraEm = reserva.iniciada().plus(Duration.ofHours(23));
        String chave = reserva.chave() + "-session";
        if (reserva.modo() == ModoCheckout.HOSPEDADO) {
            return stripe.criarSessao(reserva.tentativa(), reserva.empresa(), cliente, reserva.preco(), chave, expiraEm);
        }
        return stripe.criarSessao(reserva.tentativa(), reserva.empresa(), cliente, reserva.preco(), chave, expiraEm,
                reserva.modo());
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

    private StripeDados.Sessao aplicarSessaoReservada(Reserva reserva, StripeDados.Sessao sessao) {
        return tx.execute(status -> {
            var assinatura = assinaturas.bloquear(reserva.empresa()).orElseThrow(RegraException::ausente);
            var tentativa = tentativas.findById(reserva.tentativa()).orElseThrow(RegraException::ausente);
            if (!tentativa.temReserva(reserva.token()) || !aplicarSessao(assinatura, tentativa, sessao)) {
                return null;
            }
            return "open".equals(sessao.estado()) && sessao.expiraEm().isAfter(clock.instant())
                    ? sessao : null;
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
                || tentativa.getModoCheckout() != sessao.modo()
                || (sessao.modo() == ModoCheckout.ELEMENTS && "open".equals(sessao.estado())
                        && (sessao.clientSecret() == null || sessao.clientSecret().isBlank()))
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
            String preco, String cliente, boolean nova, ModoCheckout modo) {
    }
}
