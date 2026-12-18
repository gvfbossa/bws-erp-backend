package br.com.bossawebsolutions.bwserp.domain.repository;

import br.com.bossawebsolutions.bwserp.domain.entity.Produto;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ProdutoRepository extends JpaRepository<Produto, UUID>, JpaSpecificationExecutor<Produto> {

    long countByEmpresaIdAndIdIn(UUID empresaId, Collection<UUID> ids);

    Optional<Produto> findByIdAndEmpresaId(UUID id, UUID empresaId);

    Optional<Produto> findByEmpresaIdAndCreatedByAndChaveCadastro(UUID empresaId, UUID autor, String chaveCadastro);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Produto p where p.id=:id and p.empresaId=:empresaId")
    Optional<Produto> bloquear(UUID id, UUID empresaId);
}
