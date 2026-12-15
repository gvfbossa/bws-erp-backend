package br.com.bossawebsolutions.bwserp.domain.entity;

import br.com.bossawebsolutions.bwserp.domain.enums.Canal;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusVenda;
import br.com.bossawebsolutions.bwserp.domain.support.Valores;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "venda", uniqueConstraints = @UniqueConstraint(name = "uk_venda_usuario_chave",
        columnNames = { "empresa_id", "usuario_id", "chave_idempotencia" }), indexes = {
        @Index(name = "ix_venda_usuario_data", columnList = "usuario_id,data_venda"),
        @Index(name = "ix_venda_cliente", columnList = "cliente_id"),
        @Index(name = "ix_venda_data", columnList = "data_venda")
})
public class Venda extends RegistroEmpresa {

    @Column(nullable = false)
    private UUID usuarioId;

    @Column(length = 120, updatable = false)
    private String usuarioNomeNoEvento;

    private UUID clienteId;

    @Column(nullable = false)
    private Instant dataVenda;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 25)
    private Canal canal;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusVenda status = StatusVenda.CONFIRMADA;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal valorTotal = Valores.ZERO;

    @Column(nullable = false, length = 100)
    private String chaveIdempotencia;

    @Column(nullable = false, length = 64)
    private String payloadHash;

    @Column(length = 500)
    private String motivoCancelamento;

    private Instant canceladaEm;

    private UUID canceladaPor;

    @Column(length = 120)
    private String canceladaPorNomeNoEvento;

    @Version
    @Column(nullable = false)
    private long version;

    @OneToMany(mappedBy = "venda", cascade = CascadeType.PERSIST)
    @OrderBy("id")
    private List<ItemVenda> itens = new ArrayList<>();

    protected Venda() {
    }

    public Venda(UUID empresaId, UUID usuarioId, UUID clienteId, Canal canal, Instant dataVenda, String chaveIdempotencia,
            String payloadHash) {
        this(empresaId, usuarioId, clienteId, canal, dataVenda, chaveIdempotencia, payloadHash, null);
    }

    public Venda(UUID empresaId, UUID usuarioId, UUID clienteId, Canal canal, Instant dataVenda, String chaveIdempotencia,
            String payloadHash, String usuarioNome) {
        super(empresaId);
        this.usuarioId = usuarioId;
        this.usuarioNomeNoEvento = usuarioNome;
        this.clienteId = clienteId;
        this.canal = canal;
        this.dataVenda = dataVenda;
        this.chaveIdempotencia = chaveIdempotencia;
        this.payloadHash = payloadHash;
        auditar(usuarioId);
    }

    public void adicionarItem(ItemVenda item) {
        if (!isNew() || status != StatusVenda.CONFIRMADA || item.getVenda() != this || itens.contains(item)) {
            throw new IllegalStateException("Item não pode ser adicionado à venda.");
        }
        itens.add(item);
        valorTotal = Valores.total(valorTotal.add(item.getValorUnitario()
                .multiply(BigDecimal.valueOf(item.getQuantidade()))));
    }

    public void cancelar(String motivo, Instant instante, UUID autor) {
        cancelar(motivo, instante, autor, null);
    }

    public void cancelar(String motivo, Instant instante, UUID autor, String autorNome) {
        if (status == StatusVenda.CANCELADA) {
            return;
        }
        status = StatusVenda.CANCELADA;
        motivoCancelamento = motivo;
        canceladaEm = instante;
        canceladaPor = autor;
        canceladaPorNomeNoEvento = autorNome;
        auditar(autor);
    }

    public String getUsuarioNomeNoEvento() {
        return usuarioNomeNoEvento;
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public UUID getClienteId() {
        return clienteId;
    }

    public Instant getDataVenda() {
        return dataVenda;
    }

    public Canal getCanal() {
        return canal;
    }

    public StatusVenda getStatus() {
        return status;
    }

    public BigDecimal getValorTotal() {
        return valorTotal;
    }

    public String getChaveIdempotencia() {
        return chaveIdempotencia;
    }

    public String getPayloadHash() {
        return payloadHash;
    }

    public String getMotivoCancelamento() {
        return motivoCancelamento;
    }

    public Instant getCanceladaEm() {
        return canceladaEm;
    }

    public UUID getCanceladaPor() {
        return canceladaPor;
    }

    public long getVersion() {
        return version;
    }

    public List<ItemVenda> getItens() {
        return Collections.unmodifiableList(itens);
    }

    public String getCanceladaPorNomeNoEvento() {
        return canceladaPorNomeNoEvento;
    }
}
