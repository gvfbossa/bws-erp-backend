package br.com.bossawebsolutions.bwserp.domain.repository;

import br.com.bossawebsolutions.bwserp.domain.entity.TentativaCheckout;
import br.com.bossawebsolutions.bwserp.domain.enums.EstadoCheckout;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface TentativaCheckoutRepository extends JpaRepository<TentativaCheckout, UUID> {

    Optional<TentativaCheckout> findByAssinaturaIdAndEstadoIn(UUID id, Collection<EstadoCheckout> estados);

    Optional<TentativaCheckout> findByIdAndAssinaturaEmpresaId(UUID id, UUID empresaId);

    @Query("""
            select t from TentativaCheckout t
            where t.assinatura.empresa.id = :empresaId
                and (t.stripeSubscriptionId is not null or (t.estado = ABERTA and t.stripeSessionId is not null))
            order by t.iniciadaEm desc nulls last, t.id
            """)
    Page<TentativaCheckout> listarParaArrependimento(UUID empresaId, Pageable pagina);

    @Query(value = """
            select a.empresa_id from tentativa_checkout t join assinatura a on a.id = t.assinatura_id
            where t.estado in ('ABERTA', 'INCERTA') and t.proxima_consulta <= :agora
                and t.stripe_modo_live = :live and (t.reserva_ate is null or t.reserva_ate <= :agora)
            order by t.proxima_consulta, t.id limit 20
            """, nativeQuery = true)
    List<UUID> empresasParaReconciliar(boolean live, Instant agora);

    boolean existsByStripeSubscriptionIdAndAssinaturaEmpresaId(String stripeSubscriptionId, UUID empresaId);
}
