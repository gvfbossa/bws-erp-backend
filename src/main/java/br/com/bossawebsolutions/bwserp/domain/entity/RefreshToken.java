package br.com.bossawebsolutions.bwserp.domain.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "refresh_token")
public class RefreshToken extends RegistroEmpresa {

    @Column(nullable = false, updatable = false)
    private UUID sessaoId;

    @JsonIgnore
    @Column(nullable = false, updatable = false, length = 64)
    private String digest;

    @Column(nullable = false, updatable = false)
    private long geracao;

    private Instant consumidoEm;

    protected RefreshToken() {
    }

    public RefreshToken(Sessao sessao, String digest, Instant agora) {
        super(sessao.getEmpresaId(), agora);
        this.sessaoId = sessao.getId();
        this.digest = digest;
        this.geracao = sessao.getGeracao();
        auditar(sessao.getUsuarioId());
    }

    public Instant getConsumidoEm() {
        return consumidoEm;
    }

    public void consumir(Instant agora) {
        if (consumidoEm != null) {
            throw new IllegalStateException("Token já consumido.");
        }
        consumidoEm = agora;
    }
}
