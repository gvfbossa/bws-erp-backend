package br.com.bossawebsolutions.bwserp.domain.repository;

import br.com.bossawebsolutions.bwserp.domain.entity.Venda;
import br.com.bossawebsolutions.bwserp.domain.repository.projection.ContaAReceberProjection;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface VendaRepository extends JpaRepository<Venda, UUID>, JpaSpecificationExecutor<Venda> {

    String CONTAS_A_RECEBER = """
        from Venda v
        left join Cliente c on c.id = v.clienteId and c.empresaId = v.empresaId
        left join Pagamento p on p.vendaId = v.id and p.empresaId = v.empresaId
          and p.status = br.com.bossawebsolutions.bwserp.domain.enums.StatusPagamento.RECEBIDO
        where v.empresaId = :empresaId
          and v.status = br.com.bossawebsolutions.bwserp.domain.enums.StatusVenda.CONFIRMADA
          and (:dono is null or v.usuarioId = :dono)
          and (:cliente is null or v.clienteId = :cliente)
        group by v.id, v.clienteId, c.nome, v.dataVenda, v.valorTotal, v.createdAt
        having coalesce(sum(p.valor), 0) < v.valorTotal
          and (:parcial is null or :parcial = case when sum(p.valor) > 0 then true else false end)
        """;

    @Query(value = """
        select new br.com.bossawebsolutions.bwserp.domain.repository.projection.ContaAReceberProjection(
          v.id, v.clienteId, c.nome, v.dataVenda, v.valorTotal, coalesce(sum(p.valor), 0))
        """ + CONTAS_A_RECEBER,
        countQuery = "select count(*) from (select v.id as id\n" + CONTAS_A_RECEBER + ") contas")
    Page<ContaAReceberProjection> contasAReceber(
            UUID empresaId, UUID dono, UUID cliente, Boolean parcial, Pageable pagina);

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
