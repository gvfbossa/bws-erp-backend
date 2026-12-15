package br.com.bossawebsolutions.bwserp.domain.repository;

import br.com.bossawebsolutions.bwserp.domain.entity.RecuperacaoSenha;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RecuperacaoSenhaRepository extends JpaRepository<RecuperacaoSenha, UUID> {

    @Query("select r.usuarioId from RecuperacaoSenha r where r.digest = :digest")
    Optional<UUID> usuarioDoToken(String digest);

    Optional<RecuperacaoSenha> findByEmpresaIdAndUsuarioId(UUID empresaId, UUID usuarioId);

    Optional<RecuperacaoSenha> findByEmpresaIdAndUsuarioIdAndDigest(UUID empresaId, UUID usuarioId, String digest);
}
