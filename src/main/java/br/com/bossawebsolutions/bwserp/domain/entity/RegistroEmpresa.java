package br.com.bossawebsolutions.bwserp.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@MappedSuperclass
public abstract class RegistroEmpresa extends Registro {

    @Column(nullable = false, updatable = false)
    private UUID empresaId;

    protected RegistroEmpresa() {
    }

    protected RegistroEmpresa(UUID empresaId) {
        this.empresaId = Objects.requireNonNull(empresaId);
    }

    protected RegistroEmpresa(UUID empresaId, UUID id) {
        super(id);
        this.empresaId = Objects.requireNonNull(empresaId);
    }

    protected RegistroEmpresa(UUID empresaId, Instant criadoEm) {
        super(criadoEm);
        this.empresaId = Objects.requireNonNull(empresaId);
    }

    public UUID getEmpresaId() {
        return empresaId;
    }
}
