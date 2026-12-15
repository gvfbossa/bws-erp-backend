package br.com.bossawebsolutions.bwserp.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "empresa")
public class Empresa extends Registro {

    public static final UUID ID_INICIAL = UUID.fromString("00000000-0000-4000-8000-000000000001");

    @Column(nullable = false, length = 160)
    private String nome;

    @Column(nullable = false)
    private boolean ativo = true;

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
}
