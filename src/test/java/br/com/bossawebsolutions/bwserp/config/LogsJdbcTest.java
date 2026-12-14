package br.com.bossawebsolutions.bwserp.config;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import br.com.bossawebsolutions.bwserp.web.exception.Erros;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.sql.BatchUpdateException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.SQLWarning;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Properties;
import java.util.function.BiConsumer;
import org.hibernate.JDBCException;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.engine.jdbc.batch.JdbcBatchLogging;
import org.hibernate.engine.jdbc.batch.internal.BasicBatchKey;
import org.hibernate.engine.jdbc.batch.internal.BatchImpl;
import org.hibernate.engine.jdbc.connections.spi.ConnectionProvider;
import org.hibernate.engine.jdbc.mutation.JdbcValueBindings;
import org.hibernate.engine.jdbc.mutation.group.PreparedStatementDetails;
import org.hibernate.engine.jdbc.mutation.group.PreparedStatementGroup;
import org.hibernate.engine.jdbc.spi.JdbcCoordinator;
import org.hibernate.engine.jdbc.spi.SqlExceptionHelper;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.resource.jdbc.spi.JdbcSessionContext;
import org.hibernate.resource.jdbc.spi.JdbcSessionOwner;
import org.hibernate.sql.model.TableMapping;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jpa.autoconfigure.JpaProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;

/** Configuração real, helper e batch Hibernate reais; nenhuma conexão ou SQL executado. */
@SpringBootTest(classes = LogsJdbcTest.Propriedades.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class LogsJdbcTest {

    private static final String MARCADOR = "MARCADOR_JDBC_SINTETICO";

    private final JpaProperties propriedades;
    private final Logger root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
    private final ListAppender<ILoggingEvent> captura = new ListAppender<>();
    private StandardServiceRegistry registry;
    private SessionFactoryImplementor factory;
    private SqlExceptionHelper helper;

    @Autowired
    LogsJdbcTest(JpaProperties propriedades) {
        this.propriedades = propriedades;
    }

    @BeforeAll
    void construirHibernateSemBanco() {
        registry = new StandardServiceRegistryBuilder()
                .applySettings(new HashMap<String, Object>(propriedades.getProperties()))
                .applySetting("hibernate.boot.allow_jdbc_metadata_access", false)
                .applySetting("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect")
                .applySetting("hibernate.hbm2ddl.auto", "none")
                .applySetting("hibernate.connection.provider_class", SemConexao.class.getName()).build();
        factory = (SessionFactoryImplementor) new MetadataSources(registry).buildMetadata().buildSessionFactory();
        helper = factory.getJdbcServices().getSqlExceptionHelper();
    }

    @AfterAll
    void liberarHibernate() {
        if (factory != null) {
            factory.close();
        }
        if (registry != null) {
            StandardServiceRegistryBuilder.destroy(registry);
        }
    }

    @BeforeEach
    void capturarLogs() {
        captura.list.clear();
        captura.start();
        root.addAppender(captura);
    }

    @AfterEach
    void liberarCaptura() {
        root.detachAppender(captura);
        captura.stop();
    }

    @Test
    void propriedadesReaisPreservamDiagnosticosForaDosEmissoresSensiveis() {
        assertThat(propriedades.getProperties()).containsEntry("hibernate.jdbc.log.errors", "false")
                .containsEntry("hibernate.jdbc.log.warnings", "false");
        assertThat(((Logger) LoggerFactory.getLogger("org.hibernate.orm.jdbc.warn")).isErrorEnabled()).isFalse();
        assertThat(((Logger) LoggerFactory.getLogger("org.postgresql")).isErrorEnabled()).isFalse();
        assertThat(((Logger) LoggerFactory.getLogger("org.hibernate")).isInfoEnabled()).isTrue();
        assertThat(((Logger) LoggerFactory.getLogger(Erros.class)).isErrorEnabled()).isTrue();
        JdbcBatchLogging.BATCH_MESSAGE_LOGGER.batchingEnabled(5);
        assertThat(captura.list).hasSize(1);
        assertThat(captura.list.getFirst().getLoggerName()).isEqualTo("org.hibernate.orm.jdbc.batch");
        assertThat(captura.list.getFirst().getThrowableProxy()).isNull();
    }

    @Test
    void helperRealNaoRegistraMensagensSqlOuExcecoesEncadeadas() {
        var erro = new SQLException(MARCADOR, "23505");
        erro.setNextException(new SQLException(MARCADOR + "_ENCADEADO", "23514"));
        helper.logExceptions(erro, "SQL " + MARCADOR);
        var convertido = helper.convert(erro, MARCADOR, "SQL " + MARCADOR);
        assertThat((Throwable) convertido.getSQLException()).isSameAs(erro);
        assertThat(captura.list).isEmpty();
    }

    @Test
    void warningsDeConexaoEStatementNaoSaoEnumeradosMasSaoLimpos() throws SQLException {
        var conexao = mock(Connection.class);
        var statement = mock(Statement.class);
        var warning = new SQLWarning(MARCADOR);
        warning.setNextWarning(new SQLWarning(MARCADOR + "_ENCADEADO"));
        when(conexao.getWarnings()).thenReturn(warning);
        when(statement.getWarnings()).thenReturn(warning);
        helper.logAndClearWarnings(conexao);
        helper.logAndClearWarnings(statement);
        verify(conexao, never()).getWarnings();
        verify(statement, never()).getWarnings();
        verify(conexao).clearWarnings();
        verify(statement).clearWarnings();
        assertThat(captura.list).isEmpty();
    }

    @Test
    void falhasAoLimparWarningsNaoExponhamThrowableOuMensagem() throws SQLException {
        var conexao = mock(Connection.class);
        var statement = mock(Statement.class);
        doThrow(new SQLException(MARCADOR)).when(conexao).clearWarnings();
        doThrow(new SQLException(MARCADOR)).when(statement).clearWarnings();
        helper.logAndClearWarnings(conexao);
        helper.logAndClearWarnings(statement);
        verify(conexao).clearWarnings();
        verify(statement).clearWarnings();
        assertThat(captura.list).isEmpty();
    }

    @Test
    void batchRealEncaminhaFalhaDoStatementAoHelperProtegido() throws SQLException {
        var coordinator = mock(JdbcCoordinator.class);
        var owner = mock(JdbcSessionOwner.class);
        var context = mock(JdbcSessionContext.class);
        when(coordinator.getJdbcSessionOwner()).thenReturn(owner);
        when(owner.getJdbcSessionContext()).thenReturn(context);
        when(context.getJdbcServices()).thenReturn(factory.getJdbcServices());

        var statement = mock(PreparedStatement.class);
        var falha = new BatchUpdateException(MARCADOR, "23505", new int[0]);
        falha.setNextException(new SQLException(MARCADOR + "_ENCADEADO", "23505"));
        when(statement.executeBatch()).thenThrow(falha);
        var tabela = mock(TableMapping.class);
        when(tabela.getTableName()).thenReturn("tabela_sintetica");
        var detalhes = mock(PreparedStatementDetails.class);
        when(detalhes.getMutatingTableDetails()).thenReturn(tabela);
        when(detalhes.resolveStatement()).thenReturn(statement);
        when(detalhes.getStatement()).thenReturn(statement);
        when(detalhes.getSqlString()).thenReturn("insert into tabela_sintetica(valor) values (?)");
        var grupo = mock(PreparedStatementGroup.class);
        when(grupo.getNumberOfStatements()).thenReturn(1);
        doAnswer(invocacao -> {
            BiConsumer<String, PreparedStatementDetails> consumidor = invocacao.getArgument(0);
            consumidor.accept("tabela_sintetica", detalhes);
            return null;
        }).when(grupo).forEachStatement(any());

        var batch = new BatchImpl(new BasicBatchKey("batch_sintetico"), grupo, 2, coordinator);
        batch.addToBatch(mock(JdbcValueBindings.class), null);
        assertThatThrownBy(batch::execute).isInstanceOfSatisfying(JDBCException.class,
                erro -> assertThat((Throwable) erro.getSQLException()).isSameAs(falha));
        verify(statement).executeBatch();
        verify(coordinator).abortBatch();
        assertThat(captura.list).allSatisfy(evento -> {
            assertThat(evento.getFormattedMessage()).doesNotContain(MARCADOR);
            assertThat(evento.getThrowableProxy()).isNull();
        });
    }

    @Test
    void driverRealNaoRegistraUrlInvalidaComValorSensivelSintetico() {
        assertThat(org.postgresql.Driver.parseURL(
                "jdbc:postgresql://example.invalid/base/extra?password=" + MARCADOR, new Properties())).isNull();
        assertThat(captura.list).isEmpty();
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(JpaProperties.class)
    static class Propriedades {
    }

    public static class SemConexao implements ConnectionProvider {

        @Override
        public Connection getConnection() {
            throw new AssertionError("Teste isolado não permite conexão a banco.");
        }

        @Override
        public void closeConnection(Connection connection) {
            throw new AssertionError("Nenhuma conexão deveria existir.");
        }

        @Override
        public boolean supportsAggressiveRelease() {
            return false;
        }

        @Override
        public boolean isUnwrappableAs(Class<?> tipo) {
            return false;
        }

        @Override
        public <T> T unwrap(Class<T> tipo) {
            throw new UnsupportedOperationException();
        }
    }
}
