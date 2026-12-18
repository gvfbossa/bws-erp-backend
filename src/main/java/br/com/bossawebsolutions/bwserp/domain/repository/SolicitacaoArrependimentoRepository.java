package br.com.bossawebsolutions.bwserp.domain.repository;

import br.com.bossawebsolutions.bwserp.domain.entity.SolicitacaoArrependimento;
import br.com.bossawebsolutions.bwserp.domain.enums.SituacaoArrependimento;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface SolicitacaoArrependimentoRepository extends JpaRepository<SolicitacaoArrependimento, UUID> {

    Optional<SolicitacaoArrependimento> findByTentativaIdAndEmpresaId(UUID tentativaId, UUID empresaId);

    Optional<SolicitacaoArrependimento> findByIdAndEmpresaId(UUID id, UUID empresaId);

    Page<SolicitacaoArrependimento> findByEmpresaId(UUID empresaId, Pageable pagina);

    Page<SolicitacaoArrependimento> findBySituacao(SituacaoArrependimento situacao, Pageable pagina);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from SolicitacaoArrependimento s where s.id = :id")
    Optional<SolicitacaoArrependimento> bloquear(UUID id);
}
