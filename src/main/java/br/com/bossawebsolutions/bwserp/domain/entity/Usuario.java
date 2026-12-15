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
import java.util.UUID;

@Entity
@Table(name = "usuario", uniqueConstraints = @UniqueConstraint(name = "uk_usuario_email", columnNames = "email"))
public class Usuario extends RegistroEmpresa {

    @Column(nullable = false, length = 120)
    private String nome;

    @Column(nullable = false, length = 254)
    private String email;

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
        this.nome = nome.strip();
        this.email = email;
        this.senhaHash = senhaHash;
        this.perfil = perfil;
        auditar(autor);
    }

    public String getNome() {
        return nome;
    }

    public String getEmail() {
        return email;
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

    public void atualizar(String nome, Perfil perfil, Boolean ativo, UUID autor) {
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
