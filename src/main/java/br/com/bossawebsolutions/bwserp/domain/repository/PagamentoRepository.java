package br.com.bossawebsolutions.bwserp.domain.repository;

import br.com.bossawebsolutions.bwserp.domain.entity.Pagamento;
import br.com.bossawebsolutions.bwserp.domain.repository.projection.TotalRecebidoProjection;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PagamentoRepository extends JpaRepository<Pagamento, UUID> {

    Optional<Pagamento> findByIdAndEmpresaId(UUID id, UUID empresaId);

    boolean existsByEmpresaIdAndVendaIdAndId(UUID empresaId, UUID vendaId, UUID id);

    @Query("""
        select new br.com.bossawebsolutions.bwserp.domain.repository.projection.TotalRecebidoProjection(
          p.vendaId, sum(p.valor))
        from Pagamento p
        where p.empresaId = :empresaId and p.vendaId in :vendas
          and p.status = br.com.bossawebsolutions.bwserp.domain.enums.StatusPagamento.RECEBIDO
        group by p.vendaId
        """)
    List<TotalRecebidoProjection> totaisRecebidos(UUID empresaId, Collection<UUID> vendas);

    List<Pagamento> findByEmpresaIdAndVendaIdOrderByRecebidoEmAscIdAsc(UUID empresaId, UUID vendaId);

    Optional<Pagamento> findByEmpresaIdAndVendaIdAndUsuarioIdAndChaveIdempotencia(
            UUID empresaId, UUID vendaId, UUID usuarioId, String chave);
}
