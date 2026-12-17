package br.com.bossawebsolutions.bwserp.application.service;

import static br.com.bossawebsolutions.bwserp.application.support.DiagnosticoCheckout.evento;
import static br.com.bossawebsolutions.bwserp.application.support.DiagnosticoCheckout.verificar;

import br.com.bossawebsolutions.bwserp.application.dto.AcaoContratacao;
import br.com.bossawebsolutions.bwserp.application.dto.AssinaturaDto;
import br.com.bossawebsolutions.bwserp.application.dto.ContratacaoDto;
import br.com.bossawebsolutions.bwserp.application.dto.EstadoContratacao;
import br.com.bossawebsolutions.bwserp.application.dto.JuridicoDto;
import br.com.bossawebsolutions.bwserp.application.dto.StripeDados;
import br.com.bossawebsolutions.bwserp.application.exception.StripeIndisponivelException;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.support.ClienteStripe;
import br.com.bossawebsolutions.bwserp.application.support.DiagnosticoCheckout;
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
    private final DocumentosJuridicosService juridico;
    private final Clock clock;
    private final Clock relogioVigencia;
    private final TransactionTemplate tx;

    public CheckoutService(AssinaturaRepository assinaturas, TentativaCheckoutRepository tentativas,
            PlataformaService plataforma, ClienteStripe stripe, AuthService auth, DocumentosJuridicosService juridico, Clock clock,
            @Qualifier("relogioVigencia") Clock relogioVigencia, PlatformTransactionManager transacoes) {
        this.assinaturas = assinaturas;
        this.tentativas = tentativas;
        this.plataforma = plataforma;
        this.stripe = stripe;
        this.auth = auth;
        this.juridico = juridico;
        this.clock = clock;
        this.relogioVigencia = relogioVigencia;
        this.tx = new TransactionTemplate(transacoes);
    }

    public AssinaturaDto.Checkout contratar(Operador operador, JuridicoDto.Contratacao aceite) {
        operador.exigirAdmin();
        exigirHabilitado();
        Reserva reserva = tx.execute(status -> {
            auth.bloquearAdminCobranca(operador);
            return reservar(bloquearAssinatura(operador.empresaId()), ModoCheckout.HOSPEDADO, operador, aceite);
        });
        var sessao = reserva == null ? null : executar(reserva, true);
        return sessao == null ? null : new AssinaturaDto.Checkout(sessao.url(), sessao.expiraEm());
    }

    public ContratacaoDto.Checkout contratarElements(String token, UUID fluxo, JuridicoDto.Contratacao aceite) {
        if (!DiagnosticoCheckout.habilitado() || stripe.live()) {
            return prepararElements(token, fluxo, aceite);
        }
        DiagnosticoCheckout.iniciar();
        try {
            return prepararElements(token, fluxo, aceite);
        } finally {
            DiagnosticoCheckout.encerrar();
        }
    }

    private ContratacaoDto.Checkout prepararElements(String token, UUID fluxo, JuridicoDto.Contratacao aceite) {
        Reserva reserva = tx.execute(status -> {
            var contexto = auth.contextoDaContratacao(token, fluxo);
            var assinatura = contexto.assinatura();
            exigirHabilitado();
            if (assinatura.getStripeSubscriptionId() != null && !assinatura.isStripeTerminal()
                    && Objects.equals(assinatura.getStripeModoLive(), stripe.live())
                    && assinatura.situacaoEm(relogioVigencia.instant()) == SituacaoAssinatura.PENDENTE_PAGAMENTO) {
                evento("reserva", "assinatura_vinculada_aguarda_cobertura");
                return null;
            }
            return reservar(assinatura, ModoCheckout.ELEMENTS, contexto.operador(), aceite);
        });
        if (reserva == null) {
            evento("checkout_202", "sem_reserva");
            return null;
        }
        var sessao = executar(reserva, true);
        if (sessao == null) {
            evento("checkout_202", "sem_sessao_utilizavel");
            return null;
        }
        // A chamada ao provedor acontece sem locks. Revalidar antes de entregar a credencial da Stripe.
        return tx.execute(status -> {
            var assinatura = auth.contextoDaContratacao(token, fluxo).assinatura();
            if (!verificar("entrega.checkout_permitido", assinatura.permiteCheckout(relogioVigencia.instant()))
                    || !verificar("entrega.expiracao_futura", sessao.expiraEm().isAfter(clock.instant()))) {
                evento("checkout_202", "revalidacao_da_entrega_rejeitada");
                return null;
            }
            var tentativa = tentativas.findByIdAndAssinaturaEmpresaId(sessao.tentativa(), assinatura.getEmpresa().getId());
            if (!verificar("entrega.tentativa_do_tenant", tentativa.isPresent())) {
                evento("checkout_202", "tentativa_do_tenant_ausente");
                return null;
            }
            var atual = tentativa.orElseThrow();
            if (!verificar("entrega.tentativa_aberta", atual.abertaEm(clock.instant()))
                    || !verificar("entrega.sessao_corresponde", sessao.id().equals(atual.getStripeSessionId()))) {
                evento("checkout_202", "tentativa_mudou_antes_da_entrega");
                return null;
            }
            evento("checkout_200", "sessao_entregue");
            return new ContratacaoDto.Checkout(sessao.clientSecret(), sessao.expiraEm());
        });
    }

    public ContratacaoDto.Andamento consultarContratacao(String token, UUID fluxo) {
        return tx.execute(status -> andamento(auth.contextoDaContratacao(token, fluxo).assinatura()));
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
        Reserva reserva = tx.execute(status -> reservar(bloquearAssinatura(empresa), null, null, null));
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

    private Reserva reservar(Assinatura assinatura, ModoCheckout modoSolicitado, Operador operador,
            JuridicoDto.Contratacao aceite) {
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
            tentativa = tentativas.saveAndFlush(new TentativaCheckout(
                    assinatura, agora, stripe.live(), stripe.preco(), modoSolicitado));
        }
        if (solicitada && Objects.equals(tentativa.getStripeModoLive(), stripe.live())) {
            juridico.registrarCheckout(operador, assinatura.getId(), tentativa.getId(), nova, stripe.live(), aceite);
        }
        if (tentativa.emProcessamento(agora)) {
            evento("reserva", "ocupada");
            return null;
        }
        if (!Objects.equals(tentativa.getStripeModoLive(), stripe.live())) {
            evento("reserva", "ambiente_da_tentativa_divergente");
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
                evento("preco", "validacao_indisponivel_reagendada");
                return null;
            }
        }

        String etapa = "customer";
        try {
            String cliente = reserva.cliente();
            if (cliente == null) {
                if (criar) {
                    cliente = stripe.criarCliente(reserva.empresa(), reserva.chave() + "-customer");
                } else {
                    cliente = stripe.recuperarCliente(reserva.empresa());
                }
                if (cliente == null) {
                    reagendar(reserva);
                    evento("customer", "ausente");
                    return null;
                }
                if (!vincularCliente(reserva, cliente)) {
                    reagendar(reserva);
                    evento("customer", "reserva_perdida_antes_do_vinculo");
                    return null;
                }
            }

            StripeDados.Sessao sessao;
            if (reserva.sessao() != null) {
                etapa = "sessao_consulta";
                sessao = stripe.consultarSessao(reserva.sessao(), reserva.preco());
            } else if (criar && clock.instant().isBefore(reserva.iniciada().plus(Duration.ofHours(22)))) {
                etapa = "sessao_criacao";
                sessao = criarSessao(reserva, cliente);
            } else {
                etapa = "sessao_recuperacao";
                sessao = stripe.recuperarSessao(cliente, reserva.tentativa(), reserva.preco());
            }
            if (sessao != null) {
                etapa = "sessao_aplicacao";
                return aplicarSessaoReservada(reserva, sessao);
            }
        } catch (StripeIndisponivelException e) {
            reagendar(reserva);
            evento(etapa, "stripe_indisponivel_reagendada");
            return null;
        }
        reagendar(reserva);
        evento(etapa, "sem_sessao_correlacionada");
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
            if (!tentativa.temReserva(reserva.token())) {
                evento("sessao_aplicacao", "reserva_perdida");
                return null;
            }
            if (!aplicarSessao(assinatura, tentativa, sessao)) {
                evento("sessao_aplicacao", "sessao_rejeitada");
                return null;
            }
            if (!verificar("aplicacao.sessao_aberta", "open".equals(sessao.estado()))) {
                evento("sessao_aplicacao", "sessao_nao_aberta");
                return null;
            }
            if (!verificar("aplicacao.expiracao_futura", sessao.expiraEm().isAfter(clock.instant()))) {
                evento("sessao_aplicacao", "sessao_expirada");
                return null;
            }
            return sessao;
        });
    }

    private boolean aplicarSessao(Assinatura assinatura, TentativaCheckout tentativa, StripeDados.Sessao sessao) {
        Instant agora = clock.instant();
        Instant vigencia = relogioVigencia.instant();
        if (!verificar("aplicacao.checkout_permitido", assinatura.permiteCheckout(vigencia))
                || !verificar("aplicacao.ambiente_tentativa",
                        Objects.equals(tentativa.getStripeModoLive(), stripe.live()))
                || !verificar("aplicacao.ambiente_assinatura",
                        Objects.equals(assinatura.getStripeModoLive(), stripe.live()))) {
            tentativa.reagendar(agora);
            return false;
        }
        boolean tentativaCorresponde = verificar("aplicacao.tentativa_corresponde",
                tentativa.getId().equals(sessao.tentativa()));
        boolean tenantCorresponde = verificar("aplicacao.tenant_corresponde",
                assinatura.getEmpresa().getId().equals(sessao.empresa()));
        boolean customerCorresponde = verificar("aplicacao.customer_corresponde",
                Objects.equals(assinatura.getStripeCustomerId(), sessao.cliente()));
        boolean priceCorresponde = verificar("aplicacao.price_corresponde",
                Objects.equals(tentativa.getStripePriceId(), sessao.preco()));
        if (!tentativaCorresponde || !tenantCorresponde || !customerCorresponde || !priceCorresponde
                || !verificar("aplicacao.modo_corresponde", tentativa.getModoCheckout() == sessao.modo())
                || !verificar("aplicacao.segredo_disponivel", sessao.modo() != ModoCheckout.ELEMENTS
                        || !"open".equals(sessao.estado())
                        || (sessao.clientSecret() != null && !sessao.clientSecret().isBlank()))
                || !verificar("aplicacao.sessao_corresponde", tentativa.getStripeSessionId() == null
                        || tentativa.getStripeSessionId().equals(sessao.id()))) {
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
                    evento("sessao_aplicacao", "sessao_completa_sem_assinatura");
                    tentativa.reagendar(agora);
                    return false;
                }
                assinatura.vincularAssinaturaStripe(sessao.assinatura(), sessao.preco(), vigencia);
                tentativa.encerrar(sessao.id(), sessao.assinatura(), sessao.expiraEm());
            }
            default -> {
                evento("sessao_aplicacao", "estado_remoto_incompativel");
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
