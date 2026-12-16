package br.com.bossawebsolutions.bwserp.domain.entity;

import br.com.bossawebsolutions.bwserp.domain.enums.ModalidadeAssinatura;
import br.com.bossawebsolutions.bwserp.domain.enums.SituacaoAssinatura;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "assinatura")
public class Assinatura extends Registro {

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empresa_id", nullable = false, unique = true, updatable = false)
    private Empresa empresa;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ModalidadeAssinatura modalidade;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private SituacaoAssinatura situacao;

    private Instant pagoAte;
    private Instant carenciaAte;
    private Instant gratuidadeInicio;
    private Instant gratuidadeFim;
    private Instant cancelamentoAgendadoEm;
    private Instant encerradaEm;
    private String ultimaFaturaValida;
    private String stripeCustomerId;
    private String stripeSubscriptionId;
    private String stripePriceId;

    @Column(nullable = false)
    private long geracaoAcesso;

    @Version
    @Column(nullable = false)
    private long version;

    protected Assinatura() {
    }

    private Assinatura(Empresa empresa, ModalidadeAssinatura modalidade, SituacaoAssinatura situacao) {
        this.empresa = Objects.requireNonNull(empresa);
        if ((modalidade == ModalidadeAssinatura.INTERNA) != Empresa.ID_INICIAL.equals(empresa.getId())) {
            throw new IllegalArgumentException("Modalidade incompatível com a empresa reservada.");
        }
        this.modalidade = modalidade;
        this.situacao = situacao;
    }

    public static Assinatura pendente(Empresa empresa) {
        return new Assinatura(empresa, ModalidadeAssinatura.COMERCIAL, SituacaoAssinatura.PENDENTE_PAGAMENTO);
    }

    public static Assinatura interna(Empresa empresa) {
        return new Assinatura(empresa, ModalidadeAssinatura.INTERNA, SituacaoAssinatura.ATIVA);
    }

    public Empresa getEmpresa() {
        return empresa;
    }

    public ModalidadeAssinatura getModalidade() {
        return modalidade;
    }

    public Estado estado() {
        return new Estado(modalidade, situacao, gratuidadeInicio, gratuidadeFim);
    }

    public record Estado(ModalidadeAssinatura modalidade, SituacaoAssinatura situacao, Instant inicio, Instant fim) {
    }

    public Instant getPagoAte() {
        return pagoAte;
    }

    public Instant getCarenciaAte() {
        return carenciaAte;
    }

    public Instant getGratuidadeInicio() {
        return gratuidadeInicio;
    }

    public Instant getGratuidadeFim() {
        return gratuidadeFim;
    }

    public Instant getCancelamentoAgendadoEm() {
        return cancelamentoAgendadoEm;
    }

    public Instant getEncerradaEm() {
        return encerradaEm;
    }

    public long getGeracaoAcesso() {
        return geracaoAcesso;
    }

    public boolean elegivel(Instant agora) {
        return empresa.isAtivo() && temCobertura(agora);
    }

    public boolean permiteCobranca(Instant agora) {
        return modalidade != ModalidadeAssinatura.INTERNA
                && (empresa.isAtivo() || empresa.isAtivacaoPendente()) && !elegivel(agora);
    }

    public boolean temCobertura(Instant agora) {
        return switch (modalidade) {
            case INTERNA -> true;
            case VIP -> situacao == SituacaoAssinatura.ATIVA && !agora.isBefore(gratuidadeInicio)
                    && (gratuidadeFim == null || agora.isBefore(gratuidadeFim));
            case COMERCIAL -> coberturaComercial(agora);
        };
    }

    private boolean coberturaComercial(Instant agora) {
        if (situacao == SituacaoAssinatura.PENDENTE_PAGAMENTO || situacao == SituacaoAssinatura.SEM_COBERTURA
                || (encerradaEm != null && !agora.isBefore(encerradaEm)) || pagoAte == null) {
            return false;
        }
        if (agora.isBefore(pagoAte)) {
            return true;
        }
        return situacao == SituacaoAssinatura.INADIMPLENTE && cancelamentoAgendadoEm == null
                && encerradaEm == null && carenciaAte != null && agora.isBefore(carenciaAte);
    }

    public SituacaoAssinatura situacaoEm(Instant agora) {
        return situacao == SituacaoAssinatura.ATIVA && !temCobertura(agora)
                ? SituacaoAssinatura.SEM_COBERTURA : situacao;
    }

    public boolean temCobrancaRegistrada() {
        return stripeCustomerId != null || stripeSubscriptionId != null || stripePriceId != null
                || ultimaFaturaValida != null || pagoAte != null || carenciaAte != null
                || cancelamentoAgendadoEm != null;
    }

    public void concederVip(Instant agora, Instant fim) {
        if (modalidade == ModalidadeAssinatura.INTERNA || temCobrancaRegistrada()) {
            throw RegraException.conflito("VIP_INCOMPATIVEL", "A assinatura atual impede a concessão VIP.");
        }
        if (fim != null && !fim.isAfter(agora)) {
            throw RegraException.validacao("VIGENCIA_INVALIDA", "O término da gratuidade deve estar no futuro.");
        }
        if (!temCobertura(agora)) {
            geracaoAcesso++;
        }
        modalidade = ModalidadeAssinatura.VIP;
        situacao = SituacaoAssinatura.ATIVA;
        gratuidadeInicio = agora;
        gratuidadeFim = fim;
        encerradaEm = null;
        empresa.ativarCadastroPendente();
    }

    public void revogarVip(Instant agora) {
        if (modalidade != ModalidadeAssinatura.VIP || !temCobertura(agora)) {
            throw RegraException.conflito("VIP_INCOMPATIVEL", "A assinatura não possui gratuidade VIP vigente.");
        }
        encerrarVip(agora);
    }

    public boolean vipExpirado(Instant agora) {
        return modalidade == ModalidadeAssinatura.VIP && situacao == SituacaoAssinatura.ATIVA
                && gratuidadeFim != null && !agora.isBefore(gratuidadeFim);
    }

    public void registrarExpiracao(Instant agora) {
        if (!vipExpirado(agora)) {
            throw RegraException.conflito("VIP_INCOMPATIVEL", "A gratuidade VIP ainda não expirou.");
        }
        encerrarVip(gratuidadeFim);
    }

    private void encerrarVip(Instant momento) {
        situacao = SituacaoAssinatura.SEM_COBERTURA;
        encerradaEm = momento;
        geracaoAcesso++;
    }
}
