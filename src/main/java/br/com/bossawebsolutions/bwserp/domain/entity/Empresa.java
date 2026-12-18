package br.com.bossawebsolutions.bwserp.domain.entity;

import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.support.DocumentosCadastrais;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "empresa", uniqueConstraints = @UniqueConstraint(name = "uk_empresa_cnpj", columnNames = "cnpj"))
public class Empresa extends Registro {

    public static final UUID ID_INICIAL = UUID.fromString("00000000-0000-4000-8000-000000000001");

    @Column(nullable = false, length = 160)
    private String nome;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(nullable = false)
    private boolean ativacaoPendente;

    @Column(length = 160)
    private String razaoSocial;

    @Column(length = 14)
    private String cnpj;

    @Embedded
    private EnderecoCadastral enderecoCadastral;

    protected Empresa() {
    }

    public Empresa(String nome) {
        this.nome = validarNome(nome);
    }

    private Empresa(UUID id, String nome) {
        super(id);
        this.nome = validarNome(nome);
    }

    public static Empresa inicial(String nome) {
        return new Empresa(ID_INICIAL, nome);
    }

    public static Empresa aguardandoAtivacao(String nomeResponsavel, String razaoSocial, String cnpj,
            EnderecoCadastral endereco) {
        var empresa = new Empresa(razaoSocial == null ? nomeResponsavel : razaoSocial);
        empresa.razaoSocial = razaoSocial;
        empresa.cnpj = cnpj;
        empresa.enderecoCadastral = Objects.requireNonNull(endereco);
        empresa.ativo = false;
        empresa.ativacaoPendente = true;
        return empresa;
    }

    private static String validarNome(String nome) {
        if (nome == null || nome.isBlank() || nome.strip().length() > 160) {
            throw new IllegalArgumentException("Nome da empresa inválido.");
        }
        return nome.strip();
    }

    public String getNome() {
        return nome;
    }

    public boolean isAtivo() {
        return ativo;
    }

    public void ativarCadastroPendente() {
        if (ativacaoPendente) {
            ativo = true;
            ativacaoPendente = false;
        }
    }

    public boolean isAtivacaoPendente() {
        return ativacaoPendente;
    }

    public void atualizarEndereco(EnderecoCadastral endereco, UUID titularId) {
        this.enderecoCadastral = Objects.requireNonNull(endereco);
        auditarAtualizacao(titularId);
    }

    public void converterParaPj(String razaoSocial, String cnpj, UUID titularId) {
        if (this.cnpj != null) {
            throw RegraException.conflito("EMPRESA_JA_PJ", "A empresa já possui cadastro PJ.");
        }
        if (razaoSocial == null || razaoSocial.isBlank() || razaoSocial.strip().length() > 160) {
            throw RegraException.validacao("RAZAO_SOCIAL_INVALIDA", "Informe a razão social com até 160 caracteres.");
        }
        this.cnpj = DocumentosCadastrais.cnpj(cnpj);
        this.razaoSocial = razaoSocial.strip();
        this.nome = this.razaoSocial;
        auditarAtualizacao(titularId);
    }

    @JsonIgnore
    public String getRazaoSocial() {
        return razaoSocial;
    }

    @JsonIgnore
    public String getCnpj() {
        return cnpj;
    }

    @JsonIgnore
    public EnderecoCadastral getEnderecoCadastral() {
        return enderecoCadastral;
    }
}
