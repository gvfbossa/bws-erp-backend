package br.com.bossawebsolutions.bwserp.domain.repository;

import br.com.bossawebsolutions.bwserp.domain.entity.AuditoriaAdministrativa;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditoriaAdministrativaRepository extends JpaRepository<AuditoriaAdministrativa, UUID> {

    Optional<AuditoriaAdministrativa> findByEmpresaIdAndChaveIdempotencia(UUID empresaId, String chaveIdempotencia);
}
