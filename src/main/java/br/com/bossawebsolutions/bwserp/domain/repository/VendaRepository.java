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

    Optional<Venda> findByIdAndEmpresaId(UUID id, UUID empresaId);

    Optional<Venda> findByEmpresaIdAndUsuarioIdAndChaveIdempotencia(UUID empresaId, UUID usuarioId, String chave);

    @Query("select v.usuarioId from Venda v where v.id = :id and v.empresaId = :empresaId")
    Optional<UUID> autor(UUID id, UUID empresaId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Venda v where v.id=:id and v.empresaId=:empresaId")
    Optional<Venda> bloquear(UUID id, UUID empresaId);

    @Query("""
        select coalesce(sum(v.valorTotal), 0) from Venda v
        where v.empresaId = :empresaId
          and v.status = br.com.bossawebsolutions.bwserp.domain.enums.StatusVenda.CONFIRMADA
          and v.dataVenda >= :inicio and v.dataVenda < :fim and (:dono is null or v.usuarioId = :dono)
        """)
    BigDecimal faturamento(UUID empresaId, Instant inicio, Instant fim, UUID dono);

    @Query("""
        select coalesce(sum(i.custoUnitarioSnapshot * i.quantidade), 0) from ItemVenda i
        where i.empresaId = :empresaId
          and i.venda.status = br.com.bossawebsolutions.bwserp.domain.enums.StatusVenda.CONFIRMADA
          and i.venda.dataVenda >= :inicio and i.venda.dataVenda < :fim
          and (:dono is null or i.venda.usuarioId = :dono)
        """)
    BigDecimal custo(UUID empresaId, Instant inicio, Instant fim, UUID dono);

    @Query("""
        select coalesce(sum(p.valor), 0) from Pagamento p join Venda v on v.id = p.vendaId
        where p.empresaId = :empresaId and v.empresaId = p.empresaId
          and p.status = br.com.bossawebsolutions.bwserp.domain.enums.StatusPagamento.RECEBIDO
          and v.status = br.com.bossawebsolutions.bwserp.domain.enums.StatusVenda.CONFIRMADA
          and p.recebidoEm >= :inicio and p.recebidoEm < :fim and (:dono is null or v.usuarioId = :dono)
        """)
    BigDecimal recebimentos(UUID empresaId, Instant inicio, Instant fim, UUID dono);

    @Query("""
        select coalesce(sum(v.valorTotal), 0) from Venda v
        where v.empresaId = :empresaId
          and v.status = br.com.bossawebsolutions.bwserp.domain.enums.StatusVenda.CONFIRMADA
          and (:dono is null or v.usuarioId = :dono)
        """)
    BigDecimal totalConfirmado(UUID empresaId, UUID dono);

    @Query("""
        select coalesce(sum(p.valor), 0) from Pagamento p join Venda v on v.id = p.vendaId
        where p.empresaId = :empresaId and v.empresaId = p.empresaId
          and p.status = br.com.bossawebsolutions.bwserp.domain.enums.StatusPagamento.RECEBIDO
          and v.status = br.com.bossawebsolutions.bwserp.domain.enums.StatusVenda.CONFIRMADA
          and (:dono is null or v.usuarioId = :dono)
        """)
    BigDecimal totalRecebido(UUID empresaId, UUID dono);
}
