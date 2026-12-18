package br.com.bossawebsolutions.bwserp.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "sessao")
public class Sessao extends RegistroEmpresa {

    @Column(nullable = false, updatable = false)
    private UUID usuarioId;

    @Column(nullable = false, updatable = false)
    private Instant expiraEm;

    @Column(nullable = false)
    private Instant ultimaAtividade;

    private Instant revogadaEm;

    @Column(nullable = false)
    private long geracao;

    @Column(nullable = false, updatable = false)
    private boolean somenteCobranca;

    @Column(nullable = false, updatable = false)
    private long geracaoAcesso;

    @Column(updatable = false, length = 64)
    private String digestContratacao;

    protected Sessao() {
    }

    public Sessao(UUID empresaId, UUID usuarioId, Instant agora) {
        this(empresaId, usuarioId, agora, 0, false, null);
    }

    public static Sessao comercial(UUID empresaId, UUID usuarioId, Instant agora, long geracaoAcesso) {
        return new Sessao(empresaId, usuarioId, agora, geracaoAcesso, false, null);
    }

    public static Sessao cobranca(UUID empresaId, UUID usuarioId, Instant agora, long geracaoAcesso) {
        return new Sessao(empresaId, usuarioId, agora, geracaoAcesso, true, null);
    }

    public static Sessao contratacao(UUID empresaId, UUID usuarioId, Instant agora, long geracaoAcesso, String digest) {
        return new Sessao(empresaId, usuarioId, agora, geracaoAcesso, true, Objects.requireNonNull(digest));
    }

    private Sessao(UUID empresaId, UUID usuarioId, Instant agora, long geracaoAcesso,
            boolean somenteCobranca, String digestContratacao) {
        super(empresaId, agora);
        this.geracaoAcesso = geracaoAcesso;
        this.somenteCobranca = somenteCobranca;
        this.usuarioId = usuarioId;
        this.ultimaAtividade = agora;
        this.digestContratacao = digestContratacao;
        this.expiraEm = agora.plus(digestContratacao != null ? Duration.ofMinutes(30)
                : somenteCobranca ? Duration.ofMinutes(5) : Duration.ofHours(24));
        auditar(usuarioId);
    }

    public Sessao substituir(Instant agora) {
        if (somenteCobranca || !valida(agora)) {
            throw new IllegalStateException("Sessão inválida para substituição.");
        }
        // A criação original ancora o teto de 24 horas também na constraint do banco.
        var sucessora = comercial(getEmpresaId(), usuarioId, getCreatedAt(), geracaoAcesso);
        sucessora.ultimaAtividade = ultimaAtividade;
        sucessora.registrarAtividade(agora);
        return sucessora;
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public Instant getRevogadaEm() {
        return revogadaEm;
    }

    public Instant getExpiraEm() {
        return expiraEm;
    }

    public long geracaoDaContratacao() {
        if (digestContratacao == null) {
            throw new IllegalStateException("Sessão sem finalidade de contratação.");
        }
        return geracaoAcesso;
    }

    public long getGeracao() {
        return geracao;
    }

    public boolean correspondeAoAcesso(boolean cobranca, long geracaoAtual) {
        return digestContratacao == null && somenteCobranca == cobranca && geracaoAcesso == geracaoAtual;
    }

    public boolean valida(Instant agora) {
        return revogadaEm == null && agora.isBefore(expiraEm)
                && agora.isBefore(ultimaAtividade.plus(Duration.ofHours(8)));
    }

    public void registrarAtividade(Instant agora) {
        if (!valida(agora)) {
            throw new IllegalStateException("Sessão inválida.");
        }
        ultimaAtividade = agora.isAfter(ultimaAtividade) ? agora : ultimaAtividade;
    }

    public void rotacionar(Instant agora) {
        registrarAtividade(agora);
        geracao++;
    }

    public void revogar(Instant agora) {
        if (revogadaEm == null) {
            revogadaEm = agora;
        }
    }
}
