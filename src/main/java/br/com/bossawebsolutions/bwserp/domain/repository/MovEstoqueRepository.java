package br.com.bossawebsolutions.bwserp.domain.repository;

import br.com.bossawebsolutions.bwserp.domain.entity.MovEstoque;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface MovEstoqueRepository extends JpaRepository<MovEstoque, UUID>, JpaSpecificationExecutor<MovEstoque> {

    @Override
    @EntityGraph(attributePaths = { "lote", "lote.produto" })
    Page<MovEstoque> findAll(Specification<MovEstoque> specification, Pageable pageable);
}
