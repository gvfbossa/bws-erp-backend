package br.com.bossawebsolutions.bwserp.domain.repository;

import br.com.bossawebsolutions.bwserp.domain.entity.Venda;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface VendaRepository extends JpaRepository<Venda, UUID>, JpaSpecificationExecutor<Venda> {

    Optional<Venda> findByUsuarioIdAndChaveIdempotencia(UUID usuarioId, String chave);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Venda v where v.id=:id")
    Optional<Venda> bloquear(UUID id);

    @Query("select coalesce(sum(v.valorTotal),0) from Venda v where v.status=br.com.bossawebsolutions.bwserp.domain.enums.StatusVenda.CONFIRMADA and v.dataVenda>=:inicio and v.dataVenda<:fim and (:dono is null or v.usuarioId=:dono)")
    BigDecimal faturamento(Instant inicio, Instant fim, UUID dono);

    @Query("select coalesce(sum(i.custoUnitarioSnapshot*i.quantidade),0) from ItemVenda i where i.venda.status=br.com.bossawebsolutions.bwserp.domain.enums.StatusVenda.CONFIRMADA and i.venda.dataVenda>=:inicio and i.venda.dataVenda<:fim and (:dono is null or i.venda.usuarioId=:dono)")
    BigDecimal custo(Instant inicio, Instant fim, UUID dono);

    @Query("select coalesce(sum(p.valor),0) from Pagamento p where p.status=br.com.bossawebsolutions.bwserp.domain.enums.StatusPagamento.RECEBIDO and p.recebidoEm>=:inicio and p.recebidoEm<:fim and exists (select v.id from Venda v where v.id=p.vendaId and v.status=br.com.bossawebsolutions.bwserp.domain.enums.StatusVenda.CONFIRMADA and (:dono is null or v.usuarioId=:dono))")
    BigDecimal recebimentos(Instant inicio, Instant fim, UUID dono);

    @Query("select coalesce(sum(v.valorTotal),0) from Venda v where v.status=br.com.bossawebsolutions.bwserp.domain.enums.StatusVenda.CONFIRMADA and (:dono is null or v.usuarioId=:dono)")
    BigDecimal totalConfirmado(UUID dono);

    @Query("select coalesce(sum(p.valor),0) from Pagamento p where p.status=br.com.bossawebsolutions.bwserp.domain.enums.StatusPagamento.RECEBIDO and exists (select v.id from Venda v where v.id=p.vendaId and v.status=br.com.bossawebsolutions.bwserp.domain.enums.StatusVenda.CONFIRMADA and (:dono is null or v.usuarioId=:dono))")
    BigDecimal totalRecebido(UUID dono);
}
