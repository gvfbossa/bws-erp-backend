package br.com.bossawebsolutions.bwserp.domain.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Transient;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

@MappedSuperclass
public abstract class Registro implements Persistable<UUID> {

    @Transient
    private boolean novo = true;

    @Id
    private UUID id = UUID.randomUUID();

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = createdAt;

    private UUID createdBy;

    private UUID updatedBy;

    protected Registro() {
    }

    protected Registro(UUID id) {
        this.id = Objects.requireNonNull(id);
    }

    protected Registro(Instant criadoEm) {
        this.createdAt = criadoEm;
        this.updatedAt = criadoEm;
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    @JsonIgnore
    public boolean isNew() {
        return novo;
    }

    @PostLoad
    @PostPersist
    void persistido() {
        novo = false;
    }

    @PreUpdate
    void atualizar() {
        updatedAt = Instant.now();
    }

    protected void auditar(UUID operador) {
        if (createdBy == null) {
            createdBy = operador;
        }
        auditarAtualizacao(operador);
    }

    protected void auditarAtualizacao(UUID operador) {
        updatedBy = operador;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public UUID getCreatedBy() {
        return createdBy;
    }

    public UUID getUpdatedBy() {
        return updatedBy;
    }
}
