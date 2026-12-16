package br.com.bossawebsolutions.bwserp.integration;

import static br.com.bossawebsolutions.bwserp.web.controller.ContaPublicaController.CADASTRO;
import static br.com.bossawebsolutions.bwserp.web.controller.ContaPublicaController.REDEFINICAO;
import static br.com.bossawebsolutions.bwserp.web.controller.ContaPublicaController.SOLICITACAO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.bossawebsolutions.bwserp.application.dto.ContaPublicaDto.Cadastro;
import br.com.bossawebsolutions.bwserp.application.dto.ContaPublicaDto.Endereco;
import br.com.bossawebsolutions.bwserp.application.dto.ContaPublicaDto.Redefinicao;
import br.com.bossawebsolutions.bwserp.application.dto.ContaPublicaDto.Solicitacao;
import br.com.bossawebsolutions.bwserp.application.dto.SessaoEmitida;
import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto.Login;
import br.com.bossawebsolutions.bwserp.application.exception.AutenticacaoException;
import br.com.bossawebsolutions.bwserp.application.service.AuthService;
import br.com.bossawebsolutions.bwserp.application.service.RecuperacaoSenhaService;
import br.com.bossawebsolutions.bwserp.application.support.EmailRecuperacao;
import br.com.bossawebsolutions.bwserp.domain.entity.Empresa;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.repository.EmpresaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(PostgresSessionIT.Tempo.class)
@MockitoBean(types = EmailRecuperacao.class)
class PostgresContasPublicasIT extends PostgresIntegrationTestSupport {

    private static final String SENHA = "senha-inicial-sintetica";
    private static final String NOVA_SENHA = "senha-alterada-sintetica";

    private final MockMvc mvc;
    private final JsonMapper json;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final EmpresaRepository empresas;
    private final UsuarioRepository usuarios;
    private final PasswordEncoder encoder;
    private final AuthService auth;
    private final RecuperacaoSenhaService recuperacao;
    private final PostgresSessionIT.Relogio clock;
    private final EmailRecuperacao email;
    private final BlockingQueue<String> entregas = new LinkedBlockingQueue<>();
    private final String prefixo = UUID.randomUUID().toString();

    @Autowired
    PostgresContasPublicasIT(MockMvc mvc, JsonMapper json, JdbcTemplate jdbc, TransactionTemplate tx,
            EmpresaRepository empresas, UsuarioRepository usuarios, PasswordEncoder encoder, AuthService auth,
            RecuperacaoSenhaService recuperacao, PostgresSessionIT.Relogio clock, EmailRecuperacao email) {
        this.mvc = mvc;
        this.json = json;
        this.jdbc = jdbc;
        this.tx = tx;
        this.empresas = empresas;
        this.usuarios = usuarios;
        this.encoder = encoder;
        this.auth = auth;
        this.recuperacao = recuperacao;
        this.clock = clock;
        this.email = email;
    }

    @BeforeEach
    void simularEntrega() throws Exception {
        when(email.habilitado()).thenReturn(true);
        doAnswer(invocacao -> {
            entregas.add(invocacao.getArgument(1, String.class));
            return null;
        }).when(email).enviar(anyString(), anyString());
    }

    @AfterEach
    void limparFixtures() {
        tx.executeWithoutResult(status -> {
            for (String tabela : List.of("recuperacao_senha", "refresh_token", "sessao", "usuario", "assinatura")) {
                jdbc.update("delete from " + tabela + " where empresa_id in (select id from empresa where nome like ?)",
                        prefixo + "%");
            }
            jdbc.update("delete from empresa where nome like ?", prefixo + "%");
        });
    }

    @Test
    void cadastroPfCriaTenantPendenteComEnderecoEAdminQuePodeRecuperarSenha() throws Exception {
        String endereco = endereco();
        var resposta = enviar(CADASTRO, dadosCadastro(endereco.toUpperCase(Locale.ROOT), "012.345.678-90", null));
        assertThat(resposta.getStatus()).isEqualTo(201);
        assertThat(resposta.getContentAsString()).isEmpty();
        var usuario = usuarios.findByEmail(endereco).orElseThrow();
        var empresa = empresas.findById(usuario.getEmpresaId()).orElseThrow();
        assertThat(empresa.getNome()).isEqualTo(usuario.getNome());
        assertThat(empresa.getRazaoSocial()).isNull();
        assertThat(empresa.getCnpj()).isNull();
        assertThat(empresa.getEnderecoCadastral().getCep()).isEqualTo("01000000");
        assertThat(empresa.getEnderecoCadastral().getUf()).isEqualTo("SP");
        assertThat(empresa.isAtivo()).isFalse();
        assertThat(empresa.isAtivacaoPendente()).isTrue();
        assertThat(jdbc.queryForObject("select situacao from assinatura where empresa_id = ? and modalidade = 'COMERCIAL'",
                String.class, empresa.getId())).isEqualTo("PENDENTE_PAGAMENTO");
        assertThat(usuario.isAtivo()).isTrue();
        assertThat(usuario.getNome()).isEqualTo(prefixo + " Responsável sintético");
        assertThat(usuario.getPerfil()).isEqualTo(Perfil.ADMIN);
        assertThat(usuario.getCpf()).isEqualTo("01234567890");
        assertThat(usuario.getTelefone()).isEqualTo("11900000000");
        assertThat(encoder.matches(SENHA, usuario.getSenhaHash())).isTrue();
        assertThatThrownBy(() -> login(usuario, SENHA)).isInstanceOf(AutenticacaoException.class);
        String cobranca = auth.loginCobranca(new Login(usuario.getEmail(), SENHA)).accessToken();
        mvc.perform(get("/api/v1/assinatura").header("Authorization", "Bearer " + cobranca))
                .andExpect(status().isOk());
        String token = solicitar(usuario);
        assertThat(enviar(REDEFINICAO, new Redefinicao(token, NOVA_SENHA)).getStatus()).isEqualTo(204);
        mvc.perform(get("/api/v1/assinatura").header("Authorization", "Bearer " + cobranca))
                .andExpect(status().isUnauthorized());
        var usuarioAtual = usuarios.findByEmail(endereco).orElseThrow();
        assertThat(encoder.matches(NOVA_SENHA, usuarioAtual.getSenhaHash())).isTrue();
        assertThatThrownBy(() -> login(usuarioAtual, NOVA_SENHA)).isInstanceOf(AutenticacaoException.class);
        assertThat(enviar(CADASTRO, dadosCadastro(adminEmail(), "10987654357", null)).getStatus()).isEqualTo(409);
        assertThat(contarEmpresas()).isEqualTo(1);
    }

    @Test
    void cadastroPjArmazenaRazaoSocialCnpjEEnderecoCadastralCompleto() throws Exception {
        String endereco = endereco();
        var resposta = enviar(CADASTRO, dadosCadastro(endereco, "01234567890", "12.abc.345/01de-35"));
        assertThat(resposta.getStatus()).isEqualTo(201);
        assertThat(resposta.getContentAsString()).isEmpty();
        var usuario = usuarios.findByEmail(endereco).orElseThrow();
        var empresa = empresas.findById(usuario.getEmpresaId()).orElseThrow();
        assertThat(empresa.getNome()).isEqualTo(prefixo + " Pessoa jurídica sintética");
        assertThat(empresa.getRazaoSocial()).isEqualTo(empresa.getNome());
        assertThat(empresa.getCnpj()).isEqualTo("12ABC34501DE35");
        assertThat(empresa.isAtivacaoPendente()).isTrue();
        assertThat(jdbc.queryForObject("select situacao from assinatura where empresa_id = ? and modalidade = 'COMERCIAL'",
                String.class, empresa.getId())).isEqualTo("PENDENTE_PAGAMENTO");
        assertThat(usuario.getPerfil()).isEqualTo(Perfil.ADMIN);
        assertThat(jdbc.queryForObject("""
                select cep = ? and logradouro = ? and numero = ? and complemento = ?
                     and bairro = ? and cidade = ? and uf = ?
                from empresa where id = ?
                """, Boolean.class, "01000000", "Rua Sintética", "S/N", "Sala sintética",
                "Bairro Sintético", "Cidade Sintética", "SP", empresa.getId())).isTrue();
    }

    @ParameterizedTest
    @CsvSource({"email, EMAIL_DUPLICADO", "cpf, DOCUMENTO_DUPLICADO", "cnpj, DOCUMENTO_DUPLICADO"})
    void cadastrosConcorrentesMantemUnicidadeERollbackDoTenantPerdedor(String chave, String codigo) throws Exception {
        String endereco = endereco();
        String outroEmail = chave.equals("email") ? endereco.toUpperCase(Locale.ROOT) : endereco();
        String outroCpf = chave.equals("cpf") ? "012.345.678-90" : "109.876.543-57";
        String cnpj = chave.equals("cnpj") ? "12ABC34501DE35" : null;
        String outroCnpj = chave.equals("cnpj") ? "12.abc.345/01de-35" : null;
        var primeira = dadosCadastro(endereco, "01234567890", cnpj);
        var segunda = dadosCadastro(outroEmail, outroCpf, outroCnpj);
        var respostas = concorrer(() -> jdbc.execute("lock table empresa in share mode"),
                () -> enviar(CADASTRO, primeira), () -> enviar(CADASTRO, segunda));
        assertThat(respostas.stream().map(MockHttpServletResponse::getStatus)).containsExactlyInAnyOrder(201, 409);
        var conflito = respostas.stream().filter(r -> r.getStatus() == 409).findFirst().orElseThrow();
        assertThat(json.readTree(conflito.getContentAsString()).path("code").asString()).isEqualTo(codigo);
        assertThat(contarEmpresas()).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                select count(*) from usuario u join empresa e on u.empresa_id = e.id where e.nome like ?
                """, Integer.class, prefixo + "%")).isEqualTo(1);
    }

    @Test
    void novaEmissaoSubstituiHashERedefinicaoRevogaSoSessoesDoTitular() throws Exception {
        var titular = criarUsuario();
        var outro = criarUsuario();
        var primeiraSessao = login(titular, SENHA);
        var segundaSessao = login(titular, SENHA);
        var sessaoOutraEmpresa = login(outro, SENHA);
        String antigo = solicitar(titular);
        String token = solicitar(titular);

        assertThat(jdbc.queryForObject("select digest from recuperacao_senha where usuario_id = ?", String.class,
                titular.getId()).equals(AuthService.digest(token))).isTrue();
        assertThat(enviar(REDEFINICAO, new Redefinicao(antigo, NOVA_SENHA)).getStatus()).isEqualTo(400);
        assertThat(enviar(REDEFINICAO, new Redefinicao(token, NOVA_SENHA)).getStatus()).isEqualTo(204);
        assertThat(enviar(REDEFINICAO, new Redefinicao(token, SENHA)).getStatus()).isEqualTo(400);
        assertThat(jdbc.queryForObject("select count(*) from recuperacao_senha where usuario_id = ?", Integer.class,
                titular.getId())).isZero();
        for (var sessao : List.of(primeiraSessao, segundaSessao)) {
            mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + sessao.token().accessToken()))
                    .andExpect(status().isUnauthorized());
            assertThatThrownBy(() -> auth.refresh(sessao.refreshToken())).isInstanceOf(AutenticacaoException.class);
        }
        assertThatThrownBy(() -> login(titular, SENHA)).isInstanceOf(AutenticacaoException.class);
        login(titular, NOVA_SENHA);
        login(outro, SENHA);
        auth.refresh(sessaoOutraEmpresa.refreshToken());
    }

    @Test
    void expiracaoNoLimiteDeTrintaMinutosPreservaCredenciais() throws Exception {
        var titular = criarUsuario();
        String token = solicitar(titular);
        assertThat(jdbc.queryForObject("select expira_em = created_at + interval '30 minutes' "
                + "from recuperacao_senha where usuario_id = ?", Boolean.class, titular.getId())).isTrue();
        clock.avancar(Duration.ofMinutes(30));
        var resposta = enviar(REDEFINICAO, new Redefinicao(token, NOVA_SENHA));
        assertThat(resposta.getStatus()).isEqualTo(400);
        assertThat(json.readTree(resposta.getContentAsString()).path("code").asString())
                .isEqualTo("TOKEN_RECUPERACAO_INVALIDO");
        login(titular, SENHA);
    }

    @Test
    void redefinicoesConcorrentesConsomemOTokenUmaVez() throws Exception {
        var titular = criarUsuario();
        String token = solicitar(titular);
        String outraSenha = "outra-senha-sintetica";
        var respostas = concorrer(() -> usuarios.bloquearIdentidade(titular.getId()).orElseThrow(),
                () -> enviar(REDEFINICAO, new Redefinicao(token, NOVA_SENHA)),
                () -> enviar(REDEFINICAO, new Redefinicao(token, outraSenha)));
        assertThat(respostas.stream().map(MockHttpServletResponse::getStatus)).containsExactlyInAnyOrder(204, 400);
        login(titular, respostas.getFirst().getStatus() == 204 ? NOVA_SENHA : outraSenha);
    }

    @Test
    void falhaAoRevogarSessaoReverteSenhaEConsumoDoToken() throws Exception {
        var titular = criarUsuario();
        var sessao = login(titular, SENHA);
        String token = solicitar(titular);
        jdbc.execute("alter table sessao add constraint ck_recuperacao_rollback_it "
                + "check (usuario_id <> '" + titular.getId() + "' or revogada_em is null)");
        try {
            assertThatThrownBy(() -> recuperacao.redefinir(new Redefinicao(token, NOVA_SENHA)))
                    .isInstanceOf(DataIntegrityViolationException.class);
            login(titular, SENHA);
            assertThatThrownBy(() -> login(titular, NOVA_SENHA)).isInstanceOf(AutenticacaoException.class);
            mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + sessao.token().accessToken()))
                    .andExpect(status().isOk());
        } finally {
            jdbc.execute("alter table sessao drop constraint ck_recuperacao_rollback_it");
        }
        assertThat(enviar(REDEFINICAO, new Redefinicao(token, NOVA_SENHA)).getStatus()).isEqualTo(204);
    }

    private List<MockHttpServletResponse> concorrer(Runnable bloquear, Callable<MockHttpServletResponse> primeira,
            Callable<MockHttpServletResponse> segunda) throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        try {
            var resultados = tx.execute(status -> {
                bloquear.run();
                var concorrentes = List.of(executor.submit(primeira), executor.submit(segunda));
                long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
                while (System.nanoTime() < limite) {
                    jdbc.execute("select pg_stat_clear_snapshot()");
                    int esperando = jdbc.queryForObject("select count(*) from pg_stat_activity "
                            + "where datname = current_database() and cardinality(pg_blocking_pids(pid)) > 0",
                            Integer.class);
                    if (esperando == 2) {
                        return concorrentes;
                    }
                    try {
                        TimeUnit.MILLISECONDS.sleep(20);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException("Observação da corrida interrompida.", e);
                    }
                }
                throw new AssertionError("As duas transações não aguardaram locks no PostgreSQL.");
            });
            return List.of(resultados.getFirst().get(15, TimeUnit.SECONDS),
                    resultados.getLast().get(15, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
            assertThat(executor.awaitTermination(15, TimeUnit.SECONDS)).isTrue();
        }
    }

    private Cadastro dadosCadastro(String email, String cpf, String cnpj) {
        boolean pj = cnpj != null;
        var endereco = new Endereco("01000-000", "Rua Sintética", "S/N", pj ? "Sala sintética" : null, "Bairro Sintético",
                "Cidade Sintética", "sp");
        return new Cadastro(prefixo + " Responsável sintético", cpf, email, "+55 (11) 90000-0000", SENHA,
                pj, pj ? prefixo + " Pessoa jurídica sintética" : null, cnpj, endereco);
    }

    private int contarEmpresas() {
        return jdbc.queryForObject("select count(*) from empresa where nome like ?", Integer.class, prefixo + "%");
    }

    private Usuario criarUsuario() {
        var empresa = empresas.saveAndFlush(new Empresa(prefixo + " Empresa ativa"));
        PostgresFixtures.cobrirEmpresa(jdbc, empresa.getId());
        return usuarios.saveAndFlush(new Usuario(empresa.getId(), "Operador sintético", endereco(),
                encoder.encode(SENHA), Perfil.ADMIN, null));
    }

    private String solicitar(Usuario usuario) throws Exception {
        var resposta = enviar(SOLICITACAO, new Solicitacao(usuario.getEmail()));
        assertThat(resposta.getStatus()).isEqualTo(202);
        assertThat(resposta.getContentAsString()).isEmpty();
        String token = entregas.poll(10, TimeUnit.SECONDS);
        assertThat(token != null && token.matches("[A-Za-z0-9_-]{43}")).isTrue();
        return token;
    }

    private SessaoEmitida login(Usuario usuario, String senha) {
        return auth.login(new Login(usuario.getEmail(), senha));
    }

    private MockHttpServletResponse enviar(String rota, Object dados) throws Exception {
        return mvc.perform(post(rota).contentType("application/json").content(json.writeValueAsString(dados))
                .with(request -> {
                    request.setRemoteAddr(UUID.randomUUID().toString());
                    return request;
                })).andReturn().getResponse();
    }

    private static String endereco() {
        return UUID.randomUUID() + "@example.invalid";
    }
}
