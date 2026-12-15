package br.com.bossawebsolutions.bwserp.domain.entity;

import br.com.bossawebsolutions.bwserp.domain.enums.Forma;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusPagamento;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "pagamento", uniqueConstraints = @UniqueConstraint(name = "uk_pagamento_idempotencia",
        columnNames = { "empresa_id", "venda_id", "usuario_id", "chave_idempotencia" }),
        indexes = {
                @Index(name = "ix_pagamento_venda_status", columnList = "venda_id,status"),
                @Index(name = "ix_pagamento_venda_data", columnList = "venda_id,recebido_em,id"),
                @Index(name = "ix_pagamento_usuario", columnList = "usuario_id")
        })
public class Pagamento extends RegistroEmpresa {

    @Column(nullable = false)
    private UUID vendaId;

    @Column(nullable = false)
    private UUID usuarioId;

    @Column(length = 120, updatable = false)
    private String usuarioNomeNoEvento;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal valor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Forma forma;

    @Column(nullable = false)
    private Instant recebidoEm;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatusPagamento status = StatusPagamento.RECEBIDO;

    @Column(length = 500)
    private String motivoEstorno;

    private Instant estornadoEm;

    private UUID estornadoPor;

    @Column(length = 120)
    private String estornadoPorNomeNoEvento;

    @Column(nullable = false, length = 100)
    private String chaveIdempotencia;

    @Column(nullable = false, length = 64)
    private String payloadHash;

    protected Pagamento() {
    }

    public Pagamento(UUID empresaId, UUID vendaId, UUID usuarioId, BigDecimal valor, Forma forma, Instant recebidoEm,
            String chaveIdempotencia, String payloadHash) {
        this(empresaId, vendaId, usuarioId, valor, forma, recebidoEm, chaveIdempotencia, payloadHash, null);
    }

    public Pagamento(UUID empresaId, UUID vendaId, UUID usuarioId, BigDecimal valor, Forma forma, Instant recebidoEm,
            String chaveIdempotencia, String payloadHash, String usuarioNome) {
        super(empresaId);
        this.vendaId = vendaId;
        this.usuarioId = usuarioId;
        this.usuarioNomeNoEvento = usuarioNome;
        this.valor = valor;
        this.forma = forma;
        this.recebidoEm = recebidoEm;
        this.chaveIdempotencia = chaveIdempotencia;
        this.payloadHash = payloadHash;
        auditar(usuarioId);
    }

    public void estornar(String motivo, Instant instante, UUID autor) {
        estornar(motivo, instante, autor, null);
    }

    public void estornar(String motivo, Instant instante, UUID autor, String autorNome) {
        if (status == StatusPagamento.ESTORNADO) {
            return;
        }
        status = StatusPagamento.ESTORNADO;
        motivoEstorno = motivo;
        estornadoEm = instante;
        estornadoPor = autor;
        estornadoPorNomeNoEvento = autorNome;
        auditar(autor);
    }

    public UUID getVendaId() {
        return vendaId;
    }

    public String getUsuarioNomeNoEvento() {
        return usuarioNomeNoEvento;
    }

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public BigDecimal getValor() {
        return valor;
    }

    public Forma getForma() {
        return forma;
    }

    public Instant getRecebidoEm() {
        return recebidoEm;
    }

    public StatusPagamento getStatus() {
        return status;
    }

    public String getMotivoEstorno() {
        return motivoEstorno;
    }

    public Instant getEstornadoEm() {
        return estornadoEm;
    }

    public UUID getEstornadoPor() {
        return estornadoPor;
    }

    public String getChaveIdempotencia() {
        return chaveIdempotencia;
    }

    public String getPayloadHash() {
        return payloadHash;
    }

    public String getEstornadoPorNomeNoEvento() {
        return estornadoPorNomeNoEvento;
    }
}
