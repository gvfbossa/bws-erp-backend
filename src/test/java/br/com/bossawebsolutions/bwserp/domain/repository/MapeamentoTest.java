package br.com.bossawebsolutions.bwserp.domain.repository;

import static org.assertj.core.api.Assertions.*;

import br.com.bossawebsolutions.bwserp.domain.entity.Assinatura;
import br.com.bossawebsolutions.bwserp.domain.entity.AuditoriaAdministrativa;
import br.com.bossawebsolutions.bwserp.domain.entity.Cliente;
import br.com.bossawebsolutions.bwserp.domain.entity.Empresa;
import br.com.bossawebsolutions.bwserp.domain.entity.ItemVenda;
import br.com.bossawebsolutions.bwserp.domain.entity.Lote;
import br.com.bossawebsolutions.bwserp.domain.entity.MovEstoque;
import br.com.bossawebsolutions.bwserp.domain.entity.Pagamento;
import br.com.bossawebsolutions.bwserp.domain.entity.Produto;
import br.com.bossawebsolutions.bwserp.domain.entity.RecuperacaoSenha;
import br.com.bossawebsolutions.bwserp.domain.entity.RefreshToken;
import br.com.bossawebsolutions.bwserp.domain.entity.Registro;
import br.com.bossawebsolutions.bwserp.domain.entity.Sessao;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.entity.Venda;
import java.lang.reflect.Field;
import java.sql.Connection;
import java.util.UUID;
import org.hibernate.Hibernate;
import org.hibernate.SessionFactory;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.engine.jdbc.connections.spi.ConnectionProvider;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

class MapeamentoTest {

    @Test
    void compilaModeloEConsultasSemConexaoOuDDL() {
        var registry = new StandardServiceRegistryBuilder().applySetting("hibernate.boot.allow_jdbc_metadata_access",
                false).applySetting("hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect")
                .applySetting("hibernate.hbm2ddl.auto", "none").applySetting("hibernate.connection.provider_class",
                SemConexao.class.getName()).applySetting("hibernate.physical_naming_strategy",
                "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy").build();
        try (SessionFactory sf = new MetadataSources(registry).addAnnotatedClass(Empresa.class).addAnnotatedClass(Usuario.class)
                .addAnnotatedClass(Produto.class).addAnnotatedClass(Cliente.class).addAnnotatedClass(Lote.class)
                .addAnnotatedClass(MovEstoque.class).addAnnotatedClass(Venda.class).addAnnotatedClass(ItemVenda.class)
                .addAnnotatedClass(Pagamento.class).addAnnotatedClass(Sessao.class)
                .addAnnotatedClass(RefreshToken.class).addAnnotatedClass(RecuperacaoSenha.class)
                .addAnnotatedClass(Assinatura.class).addAnnotatedClass(AuditoriaAdministrativa.class)
                .buildMetadata().buildSessionFactory()) {
            try (var em = sf.createEntityManager()) {
                assertThat(sf.getMetamodel().entity(Cliente.class).getVersion(long.class).getName())
                        .isEqualTo("version");
                // Proxies gerados pelo Hibernate devem ler o identificador sem SQL.
                for (var entidade : new Class<?>[] { Empresa.class, Usuario.class, Produto.class, Cliente.class, Lote.class,
                        MovEstoque.class, Venda.class, ItemVenda.class, Pagamento.class, Sessao.class, RefreshToken.class,
                        RecuperacaoSenha.class, Assinatura.class }) {
                    var id = UUID.randomUUID();
                    var proxy = (Registro) em.getReference(entidade, id);
                    assertThat(Hibernate.isInitialized(proxy)).isFalse();
                    assertThat(proxy.getId()).isEqualTo(id);
                    assertThat(Hibernate.isInitialized(proxy)).isFalse();
                    var tipo = sf.getMetamodel().entity(entidade);
                    assertThat(tipo.getId(UUID.class).getJavaMember()).isInstanceOf(Field.class);
                    assertThat(tipo.getAttributes()).allSatisfy(atributo ->
                            assertThat(atributo.getJavaMember()).isInstanceOf(Field.class));
                }
                for (var repo : new Class<?>[] { UsuarioRepository.class, ProdutoRepository.class, LoteRepository.class,
                        VendaRepository.class, PagamentoRepository.class, SessaoRepository.class,
                        RefreshTokenRepository.class, RecuperacaoSenhaRepository.class, AssinaturaRepository.class,
                        AuditoriaAdministrativaRepository.class }) {
                    for (var method : repo.getMethods()) {
                        var q = method.getAnnotation(Query.class);
                        if (q == null || q.nativeQuery()) {
                            continue;
                        }
                        if (method.isAnnotationPresent(Modifying.class)) {
                            assertThatCode(() -> em.createQuery(q.value())).doesNotThrowAnyException();
                            continue;
                        }
                        assertThatCode(() -> em.createQuery(q.value(), Object.class))
                                .as(repo.getSimpleName() + "." + method.getName()).doesNotThrowAnyException();
                        if (!q.countQuery().isBlank()) {
                            assertThatCode(() -> em.createQuery(q.countQuery(), Long.class)).doesNotThrowAnyException();
                        }
                    }
                }
            }
        } finally {
            StandardServiceRegistryBuilder.destroy(registry);
        }
    }

    public static class SemConexao implements ConnectionProvider {

        public Connection getConnection() {
            throw new AssertionError("Este teste não permite conexão a banco.");
        }

        public void closeConnection(Connection c) {
            throw new AssertionError("Nenhuma conexão deveria existir.");
        }

        public boolean supportsAggressiveRelease() {
            return false;
        }

        public boolean isUnwrappableAs(Class<?> c) {
            return false;
        }

        public <T> T unwrap(Class<T> c) {
            throw new UnsupportedOperationException();
        }
    }
}
