package br.com.bossawebsolutions.bwserp.domain.repository;

import br.com.bossawebsolutions.bwserp.domain.entity.Lote;
import br.com.bossawebsolutions.bwserp.domain.repository.projection.SaldoProjection;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface LoteRepository extends JpaRepository<Lote, UUID>, JpaSpecificationExecutor<Lote> {

    @Override
    @EntityGraph(attributePaths = "produto")
    Page<Lote> findAll(Specification<Lote> specification, Pageable pageable);

    boolean existsByEmpresaIdAndId(UUID empresaId, UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from Lote l join fetch l.produto where l.empresaId=:empresaId and l.produto.id=:produtoId order by l.id")
    List<Lote> bloquearProduto(UUID produtoId, UUID empresaId);

    @Query("select l.produto.id from Lote l where l.id=:id and l.empresaId=:empresaId")
    Optional<UUID> produtoId(UUID id, UUID empresaId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from Lote l join fetch l.produto where l.id=:id and l.empresaId=:empresaId")
    Optional<Lote> bloquear(UUID id, UUID empresaId);

    @Query(value = """
        select new br.com.bossawebsolutions.bwserp.domain.repository.projection.SaldoProjection(
            p.id, p.nome, coalesce(sum(l.saldoAtual), 0),
            coalesce(sum(case when p.ativo = true and (l.validade is null or l.validade >= :hoje)
                then l.saldoAtual else 0 end), 0))
        from Produto p left join Lote l on l.produto = p and l.empresaId = p.empresaId
        where p.empresaId = :empresaId and (:produtoId is null or p.id = :produtoId)
        group by p.id, p.nome
        """, countQuery = """
        select count(p) from Produto p
        where p.empresaId = :empresaId and (:produtoId is null or p.id = :produtoId)
        """)
    Page<SaldoProjection> saldos(UUID empresaId, UUID produtoId, LocalDate hoje, Pageable page);

    @Query(value = """
        select new br.com.bossawebsolutions.bwserp.domain.repository.projection.SaldoProjection(
            p.id, p.nome, coalesce(sum(l.saldoAtual), 0),
            coalesce(sum(case when l.validade is null or l.validade >= :hoje then l.saldoAtual else 0 end), 0))
        from Produto p left join Lote l on l.produto = p and l.empresaId = p.empresaId
        where p.empresaId = :empresaId and p.ativo = true
        group by p.id, p.nome
        having coalesce(sum(case when l.validade is null or l.validade >= :hoje
            then l.saldoAtual else 0 end), 0) <= :limite
        """, countQuery = """
        select count(p) from Produto p
        where p.empresaId = :empresaId and p.ativo = true and (
            select coalesce(sum(l.saldoAtual), 0) from Lote l
            where l.empresaId = p.empresaId and l.produto = p and (l.validade is null or l.validade >= :hoje)
        ) <= :limite
        """)
    Page<SaldoProjection> baixos(UUID empresaId, LocalDate hoje, int limite, Pageable page);
}
