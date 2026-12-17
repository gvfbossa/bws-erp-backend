package br.com.bossawebsolutions.bwserp.domain.repository;

import br.com.bossawebsolutions.bwserp.domain.enums.EstadoDocumentoJuridico;
import br.com.bossawebsolutions.bwserp.domain.enums.TipoDocumentoJuridico;
import br.com.bossawebsolutions.bwserp.domain.enums.TipoManifestacaoJuridica;
import br.com.bossawebsolutions.bwserp.domain.repository.projection.DocumentoJuridico;
import br.com.bossawebsolutions.bwserp.domain.repository.projection.ManifestacaoJuridica;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class DocumentosJuridicosRepository {

    private static final String CONSULTAR_PROVAS = """
            SELECT d.*, m.id AS manifestacao_id, m.empresa_id, m.usuario_id, m.tentativa_id,
                   m.tipo AS manifestacao_tipo, m.momento, m.valor_centavos, m.moeda, m.periodicidade
              FROM manifestacao_juridica m JOIN documento_juridico d ON d.id = m.documento_id
             WHERE m.empresa_id = :empresa
            """;

    private final JdbcClient jdbc;

    public DocumentosJuridicosRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<DocumentoJuridico> vigentes(EstadoDocumentoJuridico estado, Instant agora) {
        return jdbc.sql("""
                SELECT DISTINCT ON (tipo) * FROM documento_juridico
                 WHERE estado = :estado AND vigencia_em <= :agora
                 ORDER BY tipo, vigencia_em DESC
                """).param("estado", estado.name()).param("agora", agora.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> documento(rs)).list();
    }

    public Optional<DocumentoJuridico> publicado(UUID id, EstadoDocumentoJuridico estado, Instant agora) {
        return jdbc.sql("SELECT * FROM documento_juridico WHERE id = :id AND estado = :estado AND vigencia_em <= :agora")
                .param("id", id).param("estado", estado.name()).param("agora", agora.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> documento(rs)).optional();
    }

    public void registrar(UUID assinatura, ManifestacaoJuridica prova) {
        DocumentoJuridico documento = prova.documento();
        jdbc.sql("""
                INSERT INTO manifestacao_juridica (id, empresa_id, usuario_id, assinatura_id, tentativa_id,
                    documento_id, tipo_documento, versao, hash_sha256, tipo, momento, valor_centavos, moeda, periodicidade)
                VALUES (:id, :empresa, :usuario, :assinatura, :tentativa, :documento, :tipoDocumento, :versao,
                    :hash, :tipo, :momento, :valor, :moeda, :periodicidade)
                """).param("id", prova.id()).param("empresa", prova.empresaId()).param("usuario", prova.usuarioId())
                .param("assinatura", assinatura).param("tentativa", prova.tentativaId(), Types.OTHER)
                .param("documento", documento.id()).param("tipoDocumento", documento.tipo().name())
                .param("versao", documento.versao()).param("hash", documento.hashSha256())
                .param("tipo", prova.tipo().name()).param("momento", prova.momento().atOffset(ZoneOffset.UTC))
                .param("valor", prova.valorCentavos(), Types.BIGINT).param("moeda", prova.moeda(), Types.VARCHAR)
                .param("periodicidade", prova.periodicidade(), Types.VARCHAR).update();
    }

    public List<ManifestacaoJuridica> aceitosNaTentativa(UUID empresa, UUID tentativa) {
        return jdbc.sql(CONSULTAR_PROVAS + " AND m.tentativa_id = :tentativa ORDER BY d.tipo")
                .param("empresa", empresa).param("tentativa", tentativa).query((rs, row) -> manifestacao(rs)).list();
    }

    public Page<ManifestacaoJuridica> listar(UUID empresa, Pageable pagina) {
        long total = jdbc.sql("SELECT count(*) FROM manifestacao_juridica WHERE empresa_id = :empresa")
                .param("empresa", empresa).query(Long.class).single();
        var registros = jdbc.sql(CONSULTAR_PROVAS + " ORDER BY m.momento DESC, m.id LIMIT :limite OFFSET :inicio")
                .param("empresa", empresa).param("limite", pagina.getPageSize()).param("inicio", pagina.getOffset())
                .query((rs, row) -> manifestacao(rs)).list();
        return new PageImpl<>(registros, pagina, total);
    }

    public Optional<ManifestacaoJuridica> consultar(UUID empresa, UUID id) {
        return jdbc.sql(CONSULTAR_PROVAS + " AND m.id = :id").param("empresa", empresa).param("id", id)
                .query((rs, row) -> manifestacao(rs)).optional();
    }

    private static DocumentoJuridico documento(ResultSet rs) throws SQLException {
        return new DocumentoJuridico(rs.getObject("id", UUID.class),
                TipoDocumentoJuridico.valueOf(rs.getString("tipo")), rs.getString("versao"),
                EstadoDocumentoJuridico.valueOf(rs.getString("estado")), rs.getString("conteudo"), rs.getString("hash_sha256"),
                rs.getObject("vigencia_em", OffsetDateTime.class).toInstant());
    }

    private static ManifestacaoJuridica manifestacao(ResultSet rs) throws SQLException {
        return new ManifestacaoJuridica(rs.getObject("manifestacao_id", UUID.class), rs.getObject("empresa_id", UUID.class),
                rs.getObject("usuario_id", UUID.class), rs.getObject("tentativa_id", UUID.class),
                TipoManifestacaoJuridica.valueOf(rs.getString("manifestacao_tipo")),
                rs.getObject("momento", OffsetDateTime.class).toInstant(), documento(rs),
                rs.getObject("valor_centavos", Long.class), rs.getString("moeda"), rs.getString("periodicidade"));
    }
}
