package br.com.bossawebsolutions.bwserp.domain.entity;

import br.com.bossawebsolutions.bwserp.domain.enums.TipoCliente;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.UUID;

@Entity
@Table(name = "cliente")
public class Cliente extends RegistroEmpresa {

    @Column(nullable = false, length = 160)
    private String nome;

    @Column(length = 30)
    private String documento;

    @Column(length = 30)
    private String telefone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TipoCliente tipo;

    @Column(nullable = false)
    private boolean ativo = true;

    @Version
    @Column(nullable = false)
    private long version;

    protected Cliente() {
    }

    public Cliente(UUID empresaId, String nome, String documento, String telefone, TipoCliente tipo, UUID autor) {
        super(empresaId);
        this.nome = nome.strip();
        this.documento = documento;
        this.telefone = telefone;
        this.tipo = tipo;
        auditar(autor);
    }

    public String getNome() {
        return nome;
    }

    public String getDocumento() {
        return documento;
    }

    public String getTelefone() {
        return telefone;
    }

    public TipoCliente getTipo() {
        return tipo;
    }

    public boolean isAtivo() {
        return ativo;
    }

    public long getVersion() {
        return version;
    }

    public void atualizar(long versaoEsperada, String nome, String documento, String telefone, TipoCliente tipo,
            Boolean ativo, UUID autor) {
        if (versaoEsperada != version) {
            throw RegraException.conflito("VERSAO_DESATUALIZADA",
                    "Cadastro alterado. Consulte novamente antes de editar.");
        }
        if (nome != null) {
            if (nome.isBlank()) {
                throw RegraException.validacao("NOME_INVALIDO", "Informe o nome.");
            }
            this.nome = nome.strip();
        }
        if (documento != null) {
            this.documento = documento;
        }
        if (telefone != null) {
            this.telefone = telefone;
        }
        if (tipo != null) {
            this.tipo = tipo;
        }
        if (ativo != null) {
            this.ativo = ativo;
        }
        auditar(autor);
    }
}
