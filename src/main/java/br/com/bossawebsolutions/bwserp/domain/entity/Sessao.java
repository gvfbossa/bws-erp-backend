package br.com.bossawebsolutions.bwserp.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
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

    protected Sessao() {
    }

    public Sessao(UUID empresaId, UUID usuarioId, Instant agora) {
        super(empresaId, agora);
        this.usuarioId = usuarioId;
        this.ultimaAtividade = agora;
        this.expiraEm = agora.plus(Duration.ofHours(24));
        auditar(usuarioId);
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public Instant getRevogadaEm() {
        return revogadaEm;
    }

    public long getGeracao() {
        return geracao;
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
