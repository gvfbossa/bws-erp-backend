package br.com.bossawebsolutions.bwserp.domain.entity;

import br.com.bossawebsolutions.bwserp.domain.enums.TipoOperacao;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "operacao_comercial")
public class OperacaoComercial extends RegistroEmpresa {

    @Column(nullable = false, updatable = false)
    private UUID usuarioId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 16)
    private TipoOperacao tipo;

    @Column(updatable = false)
    private UUID vendaId;

    @Column(updatable = false)
    private UUID pagamentoId;

    @Column(nullable = false, updatable = false, length = 100)
    private String chave;

    @Column(nullable = false, updatable = false)
    private short versaoConteudo = 1;

    @Column(nullable = false, updatable = false, length = 64)
    private String payloadHash;

    @Column(nullable = false, updatable = false, columnDefinition = "text")
    private String conteudo;

    private Instant concluidaEm;

    @Column(columnDefinition = "text")
    private String resultado;

    private UUID movimentoId;

    protected OperacaoComercial() {
    }

    public OperacaoComercial(UUID empresaId, UUID usuarioId, TipoOperacao tipo, UUID vendaId, UUID pagamentoId,
            String chave, String payloadHash, String conteudo, Instant criadaEm) {
        super(empresaId, criadaEm);
        this.usuarioId = usuarioId;
        this.tipo = tipo;
        this.vendaId = vendaId;
        this.pagamentoId = pagamentoId;
        this.chave = chave;
        this.payloadHash = payloadHash;
        this.conteudo = conteudo;
        auditar(usuarioId);
    }

    public void concluir(String resultado, UUID movimentoId, Instant instante) {
        if (concluidaEm != null) {
            throw new IllegalStateException("Operação já concluída.");
        }
        this.resultado = resultado;
        this.movimentoId = movimentoId;
        this.concluidaEm = instante;
        auditar(usuarioId);
    }

    public TipoOperacao getTipo() {
        return tipo;
    }

    public UUID getVendaId() {
        return vendaId;
    }

    public UUID getPagamentoId() {
        return pagamentoId;
    }

    public String getChave() {
        return chave;
    }

    public short getVersaoConteudo() {
        return versaoConteudo;
    }

    public String getPayloadHash() {
        return payloadHash;
    }

    public String getConteudo() {
        return conteudo;
    }

    public Instant getConcluidaEm() {
        return concluidaEm;
    }

    public String getResultado() {
        return resultado;
    }
}
