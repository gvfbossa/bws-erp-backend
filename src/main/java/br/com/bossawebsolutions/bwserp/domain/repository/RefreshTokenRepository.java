package br.com.bossawebsolutions.bwserp.domain.repository;

import br.com.bossawebsolutions.bwserp.domain.entity.RefreshToken;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    @Query("select r.sessaoId from RefreshToken r where r.digest = :digest")
    Optional<UUID> sessaoDoToken(String digest);

    Optional<RefreshToken> findByDigestAndEmpresaId(String digest, UUID empresaId);
}
