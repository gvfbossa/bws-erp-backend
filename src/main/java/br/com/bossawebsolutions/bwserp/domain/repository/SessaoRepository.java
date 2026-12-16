package br.com.bossawebsolutions.bwserp.domain.repository;

import br.com.bossawebsolutions.bwserp.domain.entity.Sessao;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface SessaoRepository extends JpaRepository<Sessao, UUID> {

    @Query("select s.usuarioId from Sessao s where s.id = :id")
    Optional<UUID> usuarioDaSessao(UUID id);

    @Query("select s.id from Sessao s where s.digestContratacao = :digest")
    Optional<UUID> fluxoDaContratacao(String digest);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Sessao s where s.id = :id and s.empresaId = :empresaId and s.usuarioId = :usuarioId")
    Optional<Sessao> bloquear(UUID id, UUID empresaId, UUID usuarioId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update Sessao s set s.revogadaEm = :agora where s.empresaId = :empresaId and s.usuarioId = :usuarioId and s.revogadaEm is null")
    int revogarTodas(UUID empresaId, UUID usuarioId, Instant agora);
}
