package br.com.bossawebsolutions.bwserp.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "item_venda", uniqueConstraints = @UniqueConstraint(name = "uq_item_venda_id_lote",
        columnNames = { "empresa_id", "id", "lote_id" }),
        indexes = { @Index(name = "ix_item_venda", columnList = "venda_id"),
                @Index(name = "ix_item_lote", columnList = "lote_id") })
public class ItemVenda extends RegistroEmpresa {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "venda_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_item_venda"))
    private Venda venda;

    @Column(nullable = false)
    private UUID loteId;

    @Column(nullable = false)
    private UUID produtoId;

    @Column(nullable = false)
    private int quantidade;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal valorUnitario;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal custoUnitarioSnapshot;

    protected ItemVenda() {
    }

    public ItemVenda(UUID id, Venda venda, UUID produtoId, UUID loteId, int quantidade, BigDecimal valorUnitario,
            BigDecimal custoUnitarioSnapshot, UUID autor) {
        super(venda.getEmpresaId(), id);
        this.venda = venda;
        this.produtoId = produtoId;
        this.loteId = loteId;
        this.quantidade = quantidade;
        this.valorUnitario = valorUnitario;
        this.custoUnitarioSnapshot = custoUnitarioSnapshot;
        auditar(autor);
    }

    public Venda getVenda() {
        return venda;
    }

    public UUID getLoteId() {
        return loteId;
    }

    public UUID getProdutoId() {
        return produtoId;
    }

    public int getQuantidade() {
        return quantidade;
    }

    public BigDecimal getValorUnitario() {
        return valorUnitario;
    }

    public BigDecimal getCustoUnitarioSnapshot() {
        return custoUnitarioSnapshot;
    }
}
