package br.com.bossawebsolutions.bwserp.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "recuperacao_senha")
public class RecuperacaoSenha extends RegistroEmpresa {

    @Column(nullable = false, updatable = false)
    private UUID usuarioId;

    @Column(nullable = false, length = 64)
    private String digest;

    @Column(nullable = false)
    private Instant expiraEm;

    protected RecuperacaoSenha() {
    }

    public RecuperacaoSenha(Usuario usuario, String digest, Instant agora) {
        super(usuario.getEmpresaId(), agora);
        this.usuarioId = usuario.getId();
        renovar(digest, agora);
    }

    public void renovar(String digest, Instant agora) {
        this.digest = digest;
        this.expiraEm = agora.plus(Duration.ofMinutes(30));
    }

    public boolean valida(Instant agora) {
        return agora.isBefore(expiraEm);
    }
}
