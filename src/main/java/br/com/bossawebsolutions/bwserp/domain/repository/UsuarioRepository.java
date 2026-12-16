package br.com.bossawebsolutions.bwserp.domain.repository;

import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface UsuarioRepository extends JpaRepository<Usuario, UUID>, JpaSpecificationExecutor<Usuario> {

    Optional<Usuario> findByIdAndEmpresaId(UUID id, UUID empresaId);

    Optional<Usuario> findByEmail(String email);

    boolean existsByEmail(String email);

    @Query(value = "select exists (select 1 from email_reservado_plataforma where email = :email)", nativeQuery = true)
    boolean emailReservado(String email);

    boolean existsByCpf(String cpf);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.email = :email")
    Optional<Usuario> bloquearPorEmail(String email);

    boolean existsByEmpresaIdAndPerfilAndAtivoTrue(UUID empresaId, Perfil perfil);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.id=:id and u.empresaId=:empresaId")
    Optional<Usuario> bloquear(UUID id, UUID empresaId);

    // Exclusivo da autenticação, antes de identificar a empresa.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.id=:id")
    Optional<Usuario> bloquearIdentidade(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.empresaId=:empresaId order by u.id")
    List<Usuario> bloquearEmpresa(UUID empresaId);
}
