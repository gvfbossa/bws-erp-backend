package br.com.bossawebsolutions.bwserp.domain.entity;

import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.support.Valores;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.UUID;

@Entity
@Table(name = "produto", uniqueConstraints = {
        @UniqueConstraint(name = "uk_produto_sku", columnNames = {"empresa_id", "sku"}),
        @UniqueConstraint(name = "uk_produto_cadastro_chave",
                columnNames = {"empresa_id", "created_by", "chave_cadastro"})
})
public class Produto extends RegistroEmpresa {

    @Column(nullable = false, length = 64)
    private String sku;

    @Column(nullable = false, length = 160)
    private String nome;

    @Column(length = 2000)
    private String descricao;

    private Integer pesoGramas;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal precoVenda;

    @Column(nullable = false)
    private boolean perecivel;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(length = 100, updatable = false)
    private String chaveCadastro;

    @Column(length = 64, updatable = false)
    private String cadastroHash;

    protected Produto() {
    }

    public Produto(UUID empresaId, String sku, String nome, String descricao, Integer pesoGramas, BigDecimal precoVenda,
            boolean perecivel, UUID autor) {
        this(empresaId, sku, nome, descricao, pesoGramas, precoVenda, perecivel, autor, null, null);
    }

    public Produto(UUID empresaId, String sku, String nome, String descricao, Integer pesoGramas, BigDecimal precoVenda,
            boolean perecivel, UUID autor, String chaveCadastro, String cadastroHash) {
        super(empresaId);
        this.chaveCadastro = chaveCadastro;
        this.cadastroHash = cadastroHash;
        this.sku = sku.strip().toUpperCase(Locale.ROOT);
        this.nome = nome.strip();
        this.descricao = descricao;
        this.pesoGramas = pesoGramas;
        this.precoVenda = Valores.dinheiro(precoVenda, false);
        this.perecivel = perecivel;
        auditar(autor);
    }

    public String getCadastroHash() {
        return cadastroHash;
    }

    public String getSku() {
        return sku;
    }

    public String getNome() {
        return nome;
    }

    public String getDescricao() {
        return descricao;
    }

    public Integer getPesoGramas() {
        return pesoGramas;
    }

    public BigDecimal getPrecoVenda() {
        return precoVenda;
    }

    public boolean isPerecivel() {
        return perecivel;
    }

    public boolean isAtivo() {
        return ativo;
    }

    public void atualizar(String nome, String sku, BigDecimal precoVenda, String descricao, Integer pesoGramas,
            Boolean perecivel, Boolean ativo, UUID autor) {
        if (nome != null) {
            if (nome.isBlank()) {
                throw RegraException.validacao("NOME_INVALIDO", "Informe o nome.");
            }
            this.nome = nome.strip();
        }
        if (sku != null) {
            if (sku.isBlank()) {
                throw RegraException.validacao("SKU_INVALIDO", "Informe o SKU.");
            }
            this.sku = sku.strip().toUpperCase(Locale.ROOT);
        }
        if (precoVenda != null) {
            this.precoVenda = Valores.dinheiro(precoVenda, false);
        }
        if (descricao != null) {
            this.descricao = descricao;
        }
        if (pesoGramas != null) {
            this.pesoGramas = pesoGramas;
        }
        if (perecivel != null && perecivel != this.perecivel) {
            throw RegraException.conflito("PERECIBILIDADE_IMUTAVEL",
                    "Perecibilidade não pode ser alterada; cadastre outro produto para preservar a validade dos lotes.");
        }
        if (ativo != null) {
            this.ativo = ativo;
        }
        auditar(autor);
    }
}
