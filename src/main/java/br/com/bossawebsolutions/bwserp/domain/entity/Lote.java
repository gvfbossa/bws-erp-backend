package br.com.bossawebsolutions.bwserp.domain.entity;

import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.support.Valores;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "lote", uniqueConstraints = {
        @UniqueConstraint(name = "uk_lote_produto_codigo", columnNames = { "empresa_id", "produto_id", "codigo" }),
        @UniqueConstraint(name = "uq_lote_id_produto", columnNames = { "empresa_id", "id", "produto_id" })
}, indexes = {
        @Index(name = "ix_lote_produto_id", columnList = "produto_id,id")
})
public class Lote extends RegistroEmpresa {

    @ManyToOne(optional = false)
    @JoinColumn(name = "produto_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_lote_produto"))
    private Produto produto;

    @Column(nullable = false, length = 80)
    private String codigo;

    private LocalDate fabricacao;

    private LocalDate validade;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal custoUnitario;

    @Column(nullable = false)
    private int saldoAtual;

    @Version
    @Column(nullable = false)
    private long version;

    protected Lote() {
    }

    public Lote(Produto produto, String codigo, LocalDate fabricacao, LocalDate validade, BigDecimal custoUnitario,
            UUID autor) {
        super(produto.getEmpresaId());
        this.produto = produto;
        this.codigo = codigo;
        this.fabricacao = fabricacao;
        this.validade = validade;
        this.custoUnitario = custoUnitario;
        auditar(autor);
    }

    public boolean vendavel(LocalDate hoje) {
        return produto.isAtivo() && (validade == null || !validade.isBefore(hoje));
    }

    public void movimentar(int delta, UUID autor) {
        int novo = Valores.somar(saldoAtual, delta);
        if (novo < 0) {
            throw RegraException.conflito("ESTOQUE_INSUFICIENTE", "Saldo insuficiente.");
        }
        saldoAtual = novo;
        auditar(autor);
    }

    public Produto getProduto() {
        return produto;
    }

    public String getCodigo() {
        return codigo;
    }

    public LocalDate getFabricacao() {
        return fabricacao;
    }

    public LocalDate getValidade() {
        return validade;
    }

    public BigDecimal getCustoUnitario() {
        return custoUnitario;
    }

    public int getSaldoAtual() {
        return saldoAtual;
    }

    public long getVersion() {
        return version;
    }
}
