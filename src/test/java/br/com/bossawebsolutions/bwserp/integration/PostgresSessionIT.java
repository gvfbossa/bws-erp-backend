package br.com.bossawebsolutions.bwserp.integration;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.bossawebsolutions.bwserp.application.dto.SessaoEmitida;
import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto;
import br.com.bossawebsolutions.bwserp.application.exception.AutenticacaoException;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.service.AuthService;
import br.com.bossawebsolutions.bwserp.application.service.UsuarioService;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/** PostgreSQL 17 descartável; nenhuma transação de teste envolve as chamadas dos serviços. */
@SpringBootTest(properties = "bwserp.cors-origins=http://localhost:4200")
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(PostgresSessionIT.Tempo.class)
class PostgresSessionIT extends PostgresIntegrationTestSupport {

    private static final String SENHA = "senha-exclusivamente-sintetica";
    private final AuthService auth;
    private final UsuarioService usuarios;
    private final UsuarioRepository repo;
    private final PasswordEncoder encoder;
    private final TransactionTemplate tx;
    private final JdbcTemplate jdbc;
    private final JwtDecoder decoder;
    private final Relogio clock;
    private final MockMvc mvc;
    private final JsonMapper json;
    private final List<UUID> usuariosCriados = new ArrayList<>();

    @Autowired
    PostgresSessionIT(AuthService auth, UsuarioService usuarios, UsuarioRepository repo, PasswordEncoder encoder,
            TransactionTemplate tx, JdbcTemplate jdbc, JwtDecoder decoder, Relogio clock, MockMvc mvc, JsonMapper json) {
        this.auth = auth;
        this.usuarios = usuarios;
        this.repo = repo;
        this.encoder = encoder;
        this.tx = tx;
        this.jdbc = jdbc;
        this.decoder = decoder;
        this.clock = clock;
        this.mvc = mvc;
        this.json = json;
    }

    @BeforeEach
    void ajustarTempo() {
        clock.agora.set(Instant.parse("2030-01-01T12:00:00Z"));
    }

    private Usuario criar(Perfil perfil) {
        var usuario = tx.execute(status -> repo.saveAndFlush(new Usuario(ID_INICIAL, "Operador sintético",
                UUID.randomUUID() + "@example.invalid", encoder.encode(SENHA), perfil, null)));
        usuariosCriados.add(usuario.getId());
        return usuario;
    }

    @AfterEach
    void limparUsuariosCriados() {
        tx.executeWithoutResult(status -> {
            for (UUID id : usuariosCriados) {
                jdbc.update("delete from refresh_token where sessao_id in (select id from sessao where usuario_id = ?)",
                        id);
                jdbc.update("delete from sessao where usuario_id = ?", id);
            }
            for (UUID id : usuariosCriados.reversed()) {
                jdbc.update("delete from usuario where id = ?", id);
            }
        });
    }

    private SessaoEmitida login(Usuario usuario) {
        return auth.login(new UsuariosDto.Login(usuario.getEmail(), SENHA));
    }

    private UUID sid(SessaoEmitida sessao) {
        return UUID.fromString(decoder.decode(sessao.token().accessToken()).getClaimAsString("sid"));
    }

    @Test
    void migrationDeSessoesPreservadaELoginPersisteSomenteDigestComPrazosCorretos() {
        var usuario = criar(Perfil.VENDEDOR);
        var sessao = login(usuario);
        assertThat(jdbc.queryForObject("select count(*) from flyway_schema_history where success", Integer.class))
                .isEqualTo(3);
        assertThat(jdbc.queryForObject("select digest from refresh_token where sessao_id = ?", String.class,
                sid(sessao))).isEqualTo(AuthService.digest(sessao.refreshToken()));
        assertThat(jdbc.queryForObject("select expira_em = created_at + interval '24 hours' from sessao where id = ?",
                Boolean.class, sid(sessao))).isTrue();
        var jwt = decoder.decode(sessao.token().accessToken());
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(15));
        assertThat(auth.autenticar(usuario.getId(), sid(sessao)).getId()).isEqualTo(usuario.getId());
    }

    @Test
    void rotacaoAtomicaMantemHistoricoEReusoRevogaMesmoComRollbackDoChamador() {
        var usuario = criar(Perfil.VENDEDOR);
        var original = login(usuario);
        var sucessor = auth.refresh(original.refreshToken());
        assertThat(sid(sucessor)).isEqualTo(sid(original));
        assertThat(sucessor.refreshToken()).isNotEqualTo(original.refreshToken());
        assertThat(jdbc.queryForObject("select count(*) from refresh_token where sessao_id = ?", Integer.class,
                sid(original))).isEqualTo(2);
        assertThat(jdbc.queryForObject("select consumido_em is not null from refresh_token where digest = ?",
                Boolean.class, AuthService.digest(original.refreshToken()))).isTrue();
        assertThatThrownBy(() -> tx.execute(status -> auth.refresh(original.refreshToken())))
                .isInstanceOf(AutenticacaoException.class);
        assertRevogada(usuario, original);
        assertThatThrownBy(() -> auth.refresh(sucessor.refreshToken())).isInstanceOf(AutenticacaoException.class);
    }

    @Test
    void inatividadeEExpiracaoAbsolutaNaoTemTolerancia() {
        var usuario = criar(Perfil.VENDEDOR);
        var inativa = login(usuario);
        clock.avancar(Duration.ofHours(8));
        assertThatThrownBy(() -> auth.autenticar(usuario.getId(), sidSemValidarExp(inativa)))
                .isInstanceOf(AutenticacaoException.class);
        assertThatThrownBy(() -> auth.refresh(inativa.refreshToken())).isInstanceOf(AutenticacaoException.class);
        var absoluta = login(usuario);
        UUID sid = sid(absoluta);
        for (int i = 0; i < 3; i++) {
            clock.avancar(Duration.ofHours(7));
            absoluta = auth.refresh(absoluta.refreshToken());
        }
        clock.avancar(Duration.ofHours(3));
        String token = absoluta.refreshToken();
        assertThatThrownBy(() -> auth.refresh(token)).isInstanceOf(AutenticacaoException.class);
        assertThatThrownBy(() -> auth.autenticar(usuario.getId(), sid)).isInstanceOf(AutenticacaoException.class);
    }

    @Test
    void logoutIndividualEGlobalNaoAfetamOutroUsuario() {
        var usuario = criar(Perfil.VENDEDOR);
        var outro = criar(Perfil.VENDEDOR);
        var primeira = login(usuario);
        var segunda = login(usuario);
        var terceira = login(outro);
        auth.logout(primeira.refreshToken());
        assertRevogada(usuario, primeira);
        assertThat(auth.autenticar(usuario.getId(), sid(segunda))).isNotNull();
        auth.logoutAll(segunda.refreshToken());
        assertRevogada(usuario, segunda);
        assertThat(auth.autenticar(outro.getId(), sid(terceira))).isNotNull();
        auth.logout(primeira.refreshToken());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void desativacaoOuPerfilRevogamTodasEReativacaoExigeNovoLogin(boolean perfil) {
        var admin = criar(Perfil.ADMIN);
        var usuario = criar(Perfil.VENDEDOR);
        var primeira = login(usuario);
        var segunda = login(usuario);
        var op = new Operador(admin.getId(), ID_INICIAL, Perfil.ADMIN);
        usuarios.editar(op, usuario.getId(), new UsuariosDto.Editar(null, perfil ? Perfil.ADMIN : null,
                perfil ? null : false));
        assertRevogada(usuario, primeira);
        assertRevogada(usuario, segunda);
        usuarios.editar(op, usuario.getId(), new UsuariosDto.Editar(null, null, true));
        assertRevogada(usuario, primeira);
        assertThat(auth.autenticar(usuario.getId(), sid(login(usuario)))).isNotNull();
    }

    @Test
    void duasRenovacoesConcorrentesEsperamLockERevogamFamilia() throws Exception {
        var usuario = criar(Perfil.VENDEDOR);
        var original = login(usuario);
        var executor = Executors.newFixedThreadPool(3);
        var bloqueado = new CountDownLatch(1);
        var liberar = new CountDownLatch(1);
        var iniciados = new CountDownLatch(2);
        var pid = new AtomicInteger();
        try {
            var holder = executor.submit(() -> tx.execute(status -> {
                repo.bloquearIdentidade(usuario.getId()).orElseThrow();
                pid.set(jdbc.queryForObject("select pg_backend_pid()", Integer.class));
                bloqueado.countDown();
                aguardar(liberar);
                return null;
            }));
            assertThat(bloqueado.await(10, TimeUnit.SECONDS)).isTrue();
            var primeira = executor.submit(() -> renovarContandoInicio(original, iniciados));
            var segunda = executor.submit(() -> renovarContandoInicio(original, iniciados));
            assertThat(iniciados.await(10, TimeUnit.SECONDS)).isTrue();
            long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            boolean espera = false;
            while (System.nanoTime() < limite) {
                espera = Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from pg_stat_activity "
                        + "where datname = current_database() and ? = any(pg_blocking_pids(pid)))", Boolean.class, pid.get()));
                if (espera) {
                    break;
                }
                TimeUnit.MILLISECONDS.sleep(20);
            }
            assertThat(espera).as("Espera observada no PostgreSQL").isTrue();
            liberar.countDown();
            holder.get(10, TimeUnit.SECONDS);
            assertThat(List.of(primeira.get(10, TimeUnit.SECONDS), segunda.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
            assertRevogada(usuario, original);
        } finally {
            liberar.countDown();
            executor.shutdownNow();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"logout", "logout-all", "perfil", "desativacao"})
    void renovacaoConcorrenteComRevogacaoNuncaRessuscitaSessao(String operacao) throws Exception {
        var admin = criar(Perfil.ADMIN);
        var usuario = criar(Perfil.VENDEDOR);
        var original = login(usuario);
        var executor = Executors.newFixedThreadPool(2);
        var barreira = new CyclicBarrier(2);
        try {
            var renovar = executor.submit(() -> {
                barreira.await(10, TimeUnit.SECONDS);
                return tentarRenovar(original);
            });
            var revogar = executor.submit(() -> {
                barreira.await(10, TimeUnit.SECONDS);
                switch (operacao) {
                    case "logout" -> auth.logout(original.refreshToken());
                    case "logout-all" -> {
                        try {
                            auth.logoutAll(original.refreshToken());
                        } catch (AutenticacaoException e) {
                            // Se refresh venceu, o token consumido revoga a família no próprio logout-all.
                        }
                    }
                    default -> usuarios.editar(new Operador(admin.getId(), ID_INICIAL, Perfil.ADMIN), usuario.getId(),
                            new UsuariosDto.Editar(null, operacao.equals("perfil") ? Perfil.ADMIN : null,
                                    operacao.equals("desativacao") ? false : null));
                }
                return null;
            });
            renovar.get(10, TimeUnit.SECONDS);
            revogar.get(10, TimeUnit.SECONDS);
            assertRevogada(usuario, original);
        } finally {
            executor.shutdownNow();
            assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void httpRealComPersistenciaRenovaELogoutInvalidaBearer() throws Exception {
        var usuario = criar(Perfil.VENDEDOR);
        var bootstrap = mvc.perform(get("/api/v1/auth/csrf").header("Origin", "http://localhost:4200"))
                .andExpect(status().isOk()).andReturn().getResponse();
        String csrf = json.readTree(bootstrap.getContentAsString()).path("csrfToken").asString();
        var login = mvc.perform(post("/api/v1/auth/login").header("Origin", "http://localhost:4200")
                .header("X-CSRF-TOKEN", csrf).cookie(bootstrap.getCookies()).contentType("application/json")
                .content(json.writeValueAsString(new UsuariosDto.Login(usuario.getEmail(), SENHA))))
                .andExpect(status().isOk()).andReturn().getResponse();
        var refresh = mvc.perform(post("/api/v1/auth/refresh").header("Origin", "http://localhost:4200")
                .header("X-CSRF-TOKEN", login.getHeader("X-CSRF-TOKEN")).cookie(login.getCookies()))
                .andExpect(status().isOk()).andReturn().getResponse();
        String access = json.readTree(refresh.getContentAsString()).path("accessToken").asString();
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + access)).andExpect(status().isOk());
        mvc.perform(post("/api/v1/auth/logout").header("Origin", "http://localhost:4200")
                .header("X-CSRF-TOKEN", refresh.getHeader("X-CSRF-TOKEN")).cookie(refresh.getCookies()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + access))
                .andExpect(status().isUnauthorized());
    }

    private boolean renovarContandoInicio(SessaoEmitida original, CountDownLatch iniciados) {
        iniciados.countDown();
        return tentarRenovar(original);
    }

    private boolean tentarRenovar(SessaoEmitida original) {
        try {
            auth.refresh(original.refreshToken());
            return true;
        } catch (AutenticacaoException e) {
            return false;
        }
    }

    private UUID sidSemValidarExp(SessaoEmitida sessao) {
        return jdbc.queryForObject("select sessao_id from refresh_token where digest = ?", UUID.class,
                AuthService.digest(sessao.refreshToken()));
    }

    private void assertRevogada(Usuario usuario, SessaoEmitida sessao) {
        UUID sid = sidSemValidarExp(sessao);
        assertThat(jdbc.queryForObject("select revogada_em is not null from sessao where id = ?", Boolean.class, sid))
                .isTrue();
        assertThatThrownBy(() -> auth.autenticar(usuario.getId(), sid)).isInstanceOf(AutenticacaoException.class);
    }

    private static void aguardar(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timeout do worker sintético.");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Worker interrompido.");
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Tempo {
        @Bean
        @Primary
        Relogio relogio() {
            return new Relogio();
        }
    }

    static class Relogio extends Clock {
        private final AtomicReference<Instant> agora = new AtomicReference<>(Instant.parse("2030-01-01T12:00:00Z"));

        void avancar(Duration duracao) {
            agora.updateAndGet(valor -> valor.plus(duracao));
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return agora.get();
        }
    }
}
