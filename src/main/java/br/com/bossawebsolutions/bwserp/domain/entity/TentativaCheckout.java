package br.com.bossawebsolutions.bwserp.domain.entity;

import br.com.bossawebsolutions.bwserp.domain.enums.EstadoCheckout;
import br.com.bossawebsolutions.bwserp.domain.enums.ModoCheckout;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "tentativa_checkout")
public class TentativaCheckout {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assinatura_id", nullable = false, updatable = false)
    private Assinatura assinatura;

    @Column(nullable = false, unique = true, updatable = false)
    private String chaveIdempotencia;

    private String stripeSessionId;
    private String stripeSubscriptionId;
    private Instant expiraEm;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private EstadoCheckout estado;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 16)
    private ModoCheckout modoCheckout;

    @Column(updatable = false)
    private Instant iniciadaEm;

    @Column(updatable = false)
    private Boolean stripeModoLive;

    @Column(updatable = false)
    private String stripePriceId;

    private UUID reserva;
    private Instant reservaAte;
    private Instant proximaConsulta;

    protected TentativaCheckout() {
    }

    public TentativaCheckout(Assinatura assinatura, Instant agora, boolean live, String preco, ModoCheckout modo) {
        this.assinatura = assinatura;
        this.chaveIdempotencia = "bwserp-" + UUID.randomUUID();
        this.iniciadaEm = agora;
        this.stripeModoLive = live;
        this.stripePriceId = preco;
        this.modoCheckout = Objects.requireNonNull(modo);
        this.estado = EstadoCheckout.INCERTA;
        this.proximaConsulta = agora;
    }

    public UUID getId() {
        return id;
    }

    public String getChaveIdempotencia() {
        return chaveIdempotencia;
    }

    public String getStripeSessionId() {
        return stripeSessionId;
    }

    public String getStripeSubscriptionId() {
        return stripeSubscriptionId;
    }

    public String getStripePriceId() {
        return stripePriceId;
    }

    public Boolean getStripeModoLive() {
        return stripeModoLive;
    }

    public Instant getIniciadaEm() {
        return iniciadaEm;
    }

    public EstadoCheckout getEstado() {
        return estado;
    }

    public ModoCheckout getModoCheckout() {
        return modoCheckout;
    }

    public boolean abertaEm(Instant agora) {
        return estado == EstadoCheckout.ABERTA && agora.isBefore(expiraEm);
    }

    public boolean emProcessamento(Instant agora) {
        return reservaAte != null && agora.isBefore(reservaAte);
    }

    public UUID reservar(Instant agora) {
        reserva = UUID.randomUUID();
        reservaAte = agora.plus(Duration.ofMinutes(2));
        return reserva;
    }

    public boolean temReserva(UUID token) {
        return token.equals(reserva);
    }

    public void reagendar(Instant agora) {
        liberar(agora.plus(Duration.ofMinutes(2)));
    }

    public void registrarSessao(String sessao, Instant expira, Instant agora) {
        stripeSessionId = sessao;
        expiraEm = expira;
        estado = EstadoCheckout.ABERTA;
        Instant limite = agora.plus(Duration.ofMinutes(15));
        liberar(expira.isAfter(agora) && expira.isBefore(limite) ? expira : limite);
    }

    public void encerrar(String sessao, String assinaturaStripe, Instant expira) {
        stripeSessionId = sessao;
        stripeSubscriptionId = assinaturaStripe;
        expiraEm = expira;
        estado = EstadoCheckout.ENCERRADA;
        liberar(null);
    }

    private void liberar(Instant proxima) {
        reserva = null;
        reservaAte = null;
        proximaConsulta = proxima;
    }
}
