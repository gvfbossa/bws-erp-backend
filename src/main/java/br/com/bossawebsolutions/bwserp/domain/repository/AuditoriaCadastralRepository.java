package br.com.bossawebsolutions.bwserp.domain.repository;

import br.com.bossawebsolutions.bwserp.domain.enums.OperacaoCadastral;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AuditoriaCadastralRepository {

    private final JdbcTemplate jdbc;

    public AuditoriaCadastralRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void registrar(UUID empresaId, UUID usuarioId, OperacaoCadastral operacao, Instant momento) {
        jdbc.update("""
                insert into auditoria_cadastral (id, empresa_id, usuario_id, operacao, momento)
                values (?, ?, ?, ?, ?)
                """, UUID.randomUUID(), empresaId, usuarioId, operacao.name(), Timestamp.from(momento));
    }
}
