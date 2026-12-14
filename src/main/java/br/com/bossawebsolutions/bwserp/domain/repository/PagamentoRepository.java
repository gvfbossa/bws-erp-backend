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

    @Query("""
        select new br.com.bossawebsolutions.bwserp.domain.repository.projection.TotalRecebidoProjection(
          p.vendaId, sum(p.valor))
        from Pagamento p
        where p.vendaId in :vendas
          and p.status = br.com.bossawebsolutions.bwserp.domain.enums.StatusPagamento.RECEBIDO
        group by p.vendaId
        """)
    List<TotalRecebidoProjection> totaisRecebidos(Collection<UUID> vendas);

    List<Pagamento> findByVendaIdOrderByRecebidoEmAscIdAsc(UUID vendaId);

    Optional<Pagamento> findByVendaIdAndUsuarioIdAndChaveIdempotencia(UUID vendaId, UUID usuarioId, String chave);
}
