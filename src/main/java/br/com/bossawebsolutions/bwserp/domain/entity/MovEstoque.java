package br.com.bossawebsolutions.bwserp.domain.entity;

import br.com.bossawebsolutions.bwserp.domain.enums.Movimento;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "mov_estoque", indexes = {
        @Index(name = "ix_mov_lote_data", columnList = "lote_id,created_at,id"),
        @Index(name = "ix_mov_data", columnList = "created_at,id"),
        @Index(name = "ix_mov_item_lote", columnList = "item_venda_id,lote_id"),
        @Index(name = "ix_mov_usuario", columnList = "usuario_id")
})
public class MovEstoque extends RegistroEmpresa {

    @ManyToOne(optional = false)
    @JoinColumn(name = "lote_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_mov_lote"))
    private Lote lote;

    private UUID itemVendaId;

    @Column(nullable = false)
    private UUID usuarioId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Movimento tipo;

    @Column(nullable = false)
    private int deltaQuantidade;

    @Column(length = 500)
    private String motivo;

    protected MovEstoque() {
    }

    public MovEstoque(Lote lote, UUID itemVendaId, UUID usuarioId, Movimento tipo, int deltaQuantidade, String motivo,
            Instant criadoEm) {
        super(lote.getEmpresaId(), criadoEm);
        this.lote = lote;
        this.itemVendaId = itemVendaId;
        this.usuarioId = usuarioId;
        this.tipo = tipo;
        this.deltaQuantidade = deltaQuantidade;
        this.motivo = motivo;
        auditar(usuarioId);
    }

    public Lote getLote() {
        return lote;
    }

    public UUID getItemVendaId() {
        return itemVendaId;
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public Movimento getTipo() {
        return tipo;
    }

    public int getDeltaQuantidade() {
        return deltaQuantidade;
    }

    public String getMotivo() {
        return motivo;
    }
}
