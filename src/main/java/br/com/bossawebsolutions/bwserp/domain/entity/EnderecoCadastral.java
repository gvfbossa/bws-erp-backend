package br.com.bossawebsolutions.bwserp.domain.entity;

import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.Locale;
import java.util.Set;

@Embeddable
public class EnderecoCadastral {

    private static final Set<String> UFS = Set.of("AC", "AL", "AP", "AM", "BA", "CE", "DF", "ES", "GO",
            "MA", "MT", "MS", "MG", "PA", "PB", "PR", "PE", "PI", "RJ", "RN", "RS", "RO", "RR",
            "SC", "SP", "SE", "TO");

    @Column(length = 8)
    private String cep;

    @Column(length = 160)
    private String logradouro;

    @Column(length = 20)
    private String numero;

    @Column(length = 120)
    private String complemento;

    @Column(length = 120)
    private String bairro;

    @Column(length = 120)
    private String cidade;

    @Column(length = 2)
    private String uf;

    protected EnderecoCadastral() {
    }

    public EnderecoCadastral(String cep, String logradouro, String numero, String complemento,
            String bairro, String cidade, String uf) {
        String cepInformado = cep.strip();
        if (!cepInformado.matches("[0-9]{5}-?[0-9]{3}")) {
            throw RegraException.validacao("CEP_INVALIDO", "Informe um CEP com oito dígitos.");
        }
        String ufNormalizada = uf.strip().toUpperCase(Locale.ROOT);
        if (!UFS.contains(ufNormalizada)) {
            throw RegraException.validacao("UF_INVALIDA", "Informe uma UF brasileira válida.");
        }
        this.cep = cepInformado.replace("-", "");
        this.logradouro = logradouro.strip();
        this.numero = numero.strip();
        this.complemento = complemento == null || complemento.isBlank() ? null : complemento.strip();
        this.bairro = bairro.strip();
        this.cidade = cidade.strip();
        this.uf = ufNormalizada;
    }

    public String getCep() {
        return cep;
    }

    public String getLogradouro() {
        return logradouro;
    }

    public String getNumero() {
        return numero;
    }

    public String getComplemento() {
        return complemento;
    }

    public String getBairro() {
        return bairro;
    }

    public String getCidade() {
        return cidade;
    }

    public String getUf() {
        return uf;
    }
}
