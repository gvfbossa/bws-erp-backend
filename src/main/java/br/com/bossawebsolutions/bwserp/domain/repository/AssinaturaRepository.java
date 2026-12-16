package br.com.bossawebsolutions.bwserp.domain.repository;

import br.com.bossawebsolutions.bwserp.domain.entity.Assinatura;
import br.com.bossawebsolutions.bwserp.domain.enums.ModalidadeAssinatura;
import br.com.bossawebsolutions.bwserp.domain.repository.projection.IndicadorAssinaturaProjection;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface AssinaturaRepository extends JpaRepository<Assinatura, UUID> {

    String SITUACAO_EFETIVA = """
            case when a.stripeTerminal = true and a.carenciaAte <= :agora then 'CANCELADA'
            when a.situacao = ATIVA and (
                (a.modalidade = VIP and (a.gratuidadeInicio > :agora or a.gratuidadeFim <= :agora))
                or (a.modalidade = COMERCIAL and (a.pagoAte is null or a.pagoAte <= :agora or a.encerradaEm <= :agora
                    or a.cancelamentoAgendadoEm <= :agora))
            ) then 'SEM_COBERTURA' else cast(a.situacao as String) end
            """;

    @EntityGraph(attributePaths = "empresa")
    Optional<Assinatura> findByEmpresaId(UUID empresaId);

    @Query("select a.empresa.id from Assinatura a where a.stripeSubscriptionId = :id")
    Optional<UUID> localizarEmpresaStripe(String id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Assinatura a where a.empresa.id = :empresaId")
    Optional<Assinatura> bloquear(UUID empresaId);

    @EntityGraph(attributePaths = "empresa")
    @Query("""
            select a from Assinatura a
            where (:modalidade is null or a.modalidade = :modalidade)
              and (:situacao is null or :situacao =
            """ + SITUACAO_EFETIVA + ")")
    Page<Assinatura> listar(ModalidadeAssinatura modalidade, String situacao, Instant agora, Pageable pagina);

    @Query(value = """
            select modalidade, case when stripe_terminal and carencia_ate <= :agora then 'CANCELADA'
            when situacao = 'ATIVA' and (
                (modalidade = 'VIP' and (gratuidade_inicio > :agora or gratuidade_fim <= :agora))
                or (modalidade = 'COMERCIAL' and (pago_ate is null or pago_ate <= :agora or encerrada_em <= :agora
                    or cancelamento_agendado_em <= :agora))
            ) then 'SEM_COBERTURA' else situacao end as situacao, count(*) as total
            from assinatura group by 1, 2 order by 1, 2
            """, nativeQuery = true)
    List<IndicadorAssinaturaProjection> indicadores(Instant agora);

    @Query(value = """
            select exists (select 1 from tentativa_checkout
                where assinatura_id = :id and (estado in ('ABERTA', 'INCERTA') or stripe_subscription_id is not null))
            """, nativeQuery = true)
    boolean temCheckoutIncompativel(UUID id);

    @Query(value = """
            select empresa_id from assinatura where stripe_modo_live = :live and proxima_consulta_stripe <= :agora
            order by proxima_consulta_stripe, empresa_id limit 20
            """, nativeQuery = true)
    List<UUID> empresasParaReconciliarStripe(boolean live, Instant agora);

    @Query(value = """
            select count(*) from assinatura
            where modalidade = 'COMERCIAL' and situacao = 'ATIVA'
              and pago_ate > :agora and (encerrada_em is null or encerrada_em > :agora)
              and (cancelamento_agendado_em is null or cancelamento_agendado_em > :agora)
            """, nativeQuery = true)
    long contarComerciaisComCoberturaPaga(Instant agora);

    @Query(value = """
            select * from assinatura where modalidade = 'VIP' and situacao = 'ATIVA'
                and gratuidade_fim <= :agora
            order by gratuidade_fim, id limit 100 for update skip locked
            """, nativeQuery = true)
    List<Assinatura> bloquearVipsExpirados(Instant agora);
}
