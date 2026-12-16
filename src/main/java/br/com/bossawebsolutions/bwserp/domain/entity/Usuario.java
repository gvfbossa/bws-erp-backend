package br.com.bossawebsolutions.bwserp.domain.entity;

import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "usuario", uniqueConstraints = {
        @UniqueConstraint(name = "uk_usuario_email", columnNames = "email"),
        @UniqueConstraint(name = "uk_usuario_cpf", columnNames = "cpf")
})
public class Usuario extends RegistroEmpresa {

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(nullable = false, length = 254)
    private String email;

    @Column(length = 11)
    private String cpf;

    @Column(length = 11)
    private String telefone;

    @JsonIgnore
    @Column(name = "senha_hash", nullable = false, length = 100)
    private String senhaHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Perfil perfil;

    @Column(nullable = false)
    private boolean ativo = true;

    protected Usuario() {
    }

    public Usuario(UUID empresaId, String nome, String email, String senhaHash, Perfil perfil, UUID autor) {
        super(empresaId);
        if (perfil == Perfil.SUPER_ADMIN) {
            throw RegraException.proibido();
        }
        this.nome = nome.strip();
        this.email = email;
        this.senhaHash = senhaHash;
        this.perfil = perfil;
        auditar(autor);
    }

    private Usuario(UUID id, String nome, String email, String senhaHash) {
        super(Empresa.ID_INICIAL, id);
        this.nome = nome.strip();
        this.email = email;
        this.senhaHash = senhaHash;
        this.perfil = Perfil.SUPER_ADMIN;
    }

    public static Usuario permanente(UUID id, String nome, String email, String senhaHash) {
        return new Usuario(id, nome, email, senhaHash);
    }

    public static Usuario responsavelCadastro(UUID empresaId, String nome, String email, String senhaHash,
            String cpf, String telefone) {
        var usuario = new Usuario(empresaId, nome, email, senhaHash, Perfil.ADMIN, null);
        usuario.cpf = Objects.requireNonNull(cpf);
        usuario.telefone = Objects.requireNonNull(telefone);
        return usuario;
    }

    public String getNome() {
        return nome;
    }

    public String getEmail() {
        return email;
    }

    @JsonIgnore
    public String getCpf() {
        return cpf;
    }

    @JsonIgnore
    public String getTelefone() {
        return telefone;
    }

    @JsonIgnore
    public String getSenhaHash() {
        return senhaHash;
    }

    public Perfil getPerfil() {
        return perfil;
    }

    public boolean isAtivo() {
        return ativo;
    }

    public void redefinirSenha(String senhaHash) {
        this.senhaHash = senhaHash;
        auditarAtualizacao(getId());
    }

    public void atualizar(String nome, Perfil perfil, Boolean ativo, UUID autor) {
        if (this.perfil == Perfil.SUPER_ADMIN || perfil == Perfil.SUPER_ADMIN) {
            throw RegraException.proibido();
        }
        if (nome != null) {
            if (nome.isBlank()) {
                throw RegraException.validacao("NOME_INVALIDO", "Informe o nome.");
            }
            this.nome = nome.strip();
        }
        if (perfil != null) {
            this.perfil = perfil;
        }
        if (ativo != null) {
            this.ativo = ativo;
        }
        auditar(autor);
    }
}
