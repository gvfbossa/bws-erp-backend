package br.com.bossawebsolutions.bwserp.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.bossawebsolutions.bwserp.application.dto.ContaPublicaDto.Cadastro;
import br.com.bossawebsolutions.bwserp.application.dto.ContaPublicaDto.Endereco;
import br.com.bossawebsolutions.bwserp.application.dto.SessaoEmitida;
import br.com.bossawebsolutions.bwserp.application.dto.UsuariosDto.Login;
import br.com.bossawebsolutions.bwserp.application.exception.AutenticacaoException;
import br.com.bossawebsolutions.bwserp.application.service.AuthService;
import br.com.bossawebsolutions.bwserp.application.service.CadastroEmpresaService;
import br.com.bossawebsolutions.bwserp.domain.entity.Empresa;
import br.com.bossawebsolutions.bwserp.domain.entity.RecuperacaoSenha;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.repository.EmpresaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.RecuperacaoSenhaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import br.com.bossawebsolutions.bwserp.web.controller.MinhaContaController;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = { "bwserp.juridico.documentos-sinteticos=true",
        "bwserp.cors-origins=http://localhost:4200" })
@MockitoSpyBean(types = JwtEncoder.class)
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Sql("/documentos-juridicos-sinteticos.sql")
class PostgresMinhaContaIT extends PostgresIntegrationTestSupport {

    private static final String CONTA = MinhaContaController.ROTA;
    private static final String EMPRESA = CONTA + "/empresa";
    private static final String ENDERECO = EMPRESA + "/endereco";
    private static final String CONVERSAO = EMPRESA + "/conversao-pj";
    private static final String SENHA = "Senha1!sintetica";
    private static final String NOVA_SENHA = "Senha2!sintetica";
    private static final String NOVO_ENDERECO = """
            {"cep":"02000-000","logradouro":"Rua Nova","numero":"1","bairro":"Bairro","cidade":"Cidade","uf":"SP"}
            """;
    private static final String PJ = """
            {"razaoSocial":"Pessoa Jurídica Sintética","cnpj":"12.ABC.345/01DE-35"}
            """;

    private final MockMvc mvc;
    private final JdbcTemplate jdbc;
    private final CadastroEmpresaService cadastro;
    private final AuthService auth;
    private final UsuarioRepository usuarios;
    private final EmpresaRepository empresas;
    private final RecuperacaoSenhaRepository recuperacoes;
    private final PasswordEncoder encoder;
    private final JwtEncoder jwt;
    private final JsonMapper json;

    @Autowired
    PostgresMinhaContaIT(MockMvc mvc, JdbcTemplate jdbc, CadastroEmpresaService cadastro, AuthService auth,
            UsuarioRepository usuarios, EmpresaRepository empresas, RecuperacaoSenhaRepository recuperacoes,
            PasswordEncoder encoder, JwtEncoder jwt, JsonMapper json) {
        this.mvc = mvc;
        this.jdbc = jdbc;
        this.cadastro = cadastro;
        this.auth = auth;
        this.usuarios = usuarios;
        this.empresas = empresas;
        this.recuperacoes = recuperacoes;
        this.encoder = encoder;
        this.jwt = jwt;
        this.json = json;
    }

    @Test
    void titularidadeDadosPessoaisEnderecoEIsolamento() throws Exception {
        var titular = titular("01234567890");
        var outra = titular("10987654357");
        var admin = usuario(titular.getEmpresaId(), Perfil.ADMIN);
        var vendedor = usuario(titular.getEmpresaId(), Perfil.VENDEDOR);
        var legado = empresas.saveAndFlush(new Empresa("Legado sintético"));
        PostgresFixtures.cobrirEmpresa(jdbc, legado.getId());
        var adminLegado = usuario(legado.getId(), Perfil.ADMIN);
        String acesso = token(titular);
        String acessoAdmin = token(admin);

        enviar(acesso, get(CONTA)).andExpect(status().isOk())
                .andExpect(jsonPath("$.titularContratacao").value(true))
                .andExpect(jsonPath("$.cpf").value(titular.getCpf()))
                .andExpect(jsonPath("$.email").value(titular.getEmail()));
        enviar(token(vendedor), patch(CONTA), "{\"telefone\":\"+55 (11) 90000-0001\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.telefone").value("11900000001"))
                .andExpect(jsonPath("$.titularContratacao").value(false));
        enviar(acesso, patch(CONTA), "{\"nome\":\"Novo nome sintético\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.nome").value("Novo nome sintético"));
        enviar(acesso, patch(CONTA), "{\"telefone\":\"123\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("TELEFONE_INVALIDO"));

        for (String naoTitular : List.of(acessoAdmin, token(adminLegado))) {
            enviar(naoTitular, get(EMPRESA)).andExpect(status().isForbidden());
            enviar(naoTitular, patch(ENDERECO), NOVO_ENDERECO).andExpect(status().isForbidden());
            enviar(naoTitular, post(CONVERSAO), PJ).andExpect(status().isForbidden());
        }
        enviar(acessoAdmin, patch("/api/v1/usuarios/{id}", titular.getId()), "{\"ativo\":false}")
                .andExpect(status().isForbidden());
        enviar(acessoAdmin, patch("/api/v1/usuarios/{id}", titular.getId()), "{\"perfil\":\"VENDEDOR\"}")
                .andExpect(status().isForbidden());
        assertThatThrownBy(() -> usuarios.deleteById(titular.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);

        enviar(acesso, patch(ENDERECO).header("X-Empresa-Id", outra.getEmpresaId().toString()), NOVO_ENDERECO)
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(titular.getEmpresaId().toString()))
                .andExpect(jsonPath("$.endereco.cep").value("02000000"));
        enviar(token(outra), get(EMPRESA)).andExpect(status().isOk())
                .andExpect(jsonPath("$.endereco.cep").value("01000000"));
        assertThat(operacoes(titular)).containsExactly("DADOS_PESSOAIS", "ENDERECO");
    }

    @Test
    void senhaRenovaSessaoAtualRevogaDemaisEInvalidaRecuperacaoSobConcorrencia() throws Exception {
        var titular = titular("12345678909");
        var atual = auth.login(new Login(titular.getEmail(), SENHA));
        var outraSessao = auth.login(new Login(titular.getEmail(), SENHA));
        recuperacoes.saveAndFlush(new RecuperacaoSenha(titular, "a".repeat(64), Instant.now()));
        var outro = usuario(titular.getEmpresaId(), Perfil.VENDEDOR);
        String acessoOutro = token(outro);

        trocarSenha(atual.token().accessToken(), outraSessao.refreshToken(), SENHA, NOVA_SENHA)
                .andExpect(status().isUnauthorized()).andExpect(header().doesNotExist("Set-Cookie"));
        trocarSenha(atual, "Senha3!incorreta", NOVA_SENHA)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("SENHA_ATUAL_INVALIDA"));
        trocarSenha(atual, SENHA, "Áá1!" + "é".repeat(36))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("SENHA_INVALIDA"));

        var respostas = concorrer(
                () -> trocarSenha(atual, SENHA, NOVA_SENHA).andReturn().getResponse(),
                () -> trocarSenha(outraSessao, SENHA, NOVA_SENHA).andReturn().getResponse());
        assertThat(respostas).extracting(MockHttpServletResponse::getStatus).containsExactlyInAnyOrder(200, 401);
        var sucesso = respostas.stream().filter(resposta -> resposta.getStatus() == 200).findFirst().orElseThrow();
        var token = json.readTree(sucesso.getContentAsString());
        assertThat(token.path("refreshToken").isMissingNode()).isTrue();
        var sucessora = sucesso.getCookie("__Host-bwserp-refresh");
        assertThat(sucessora).isNotNull();
        assertThat(sucessora.isHttpOnly()).isTrue();
        assertThat(sucesso.getHeader("X-CSRF-TOKEN")).isNotBlank();

        for (var anterior : List.of(atual, outraSessao)) {
            enviar(anterior.token().accessToken(), get(CONTA)).andExpect(status().isUnauthorized());
            assertThatThrownBy(() -> auth.refresh(anterior.refreshToken())).isInstanceOf(AutenticacaoException.class);
        }
        enviar(token.path("accessToken").asString(), get(CONTA)).andExpect(status().isOk());
        assertThat(auth.refresh(sucessora.getValue()).token().usuario().id()).isEqualTo(titular.getId());
        assertThatThrownBy(() -> token(titular)).isInstanceOf(AutenticacaoException.class);
        auth.login(new Login(titular.getEmail(), NOVA_SENHA));
        enviar(acessoOutro, get(CONTA)).andExpect(status().isOk());
        assertThat(recuperacoes.findByEmpresaIdAndUsuarioId(titular.getEmpresaId(), titular.getId())).isEmpty();
        assertThat(operacoes(titular)).containsExactly("TROCA_SENHA");
    }

    @Test
    void falhaNaEmissaoReverteSenhaRecuperacaoERevogacoes() throws Exception {
        var titular = titular("39053344705");
        var atual = auth.login(new Login(titular.getEmail(), SENHA));
        var outra = auth.login(new Login(titular.getEmail(), SENHA));
        recuperacoes.saveAndFlush(new RecuperacaoSenha(titular, "b".repeat(64), Instant.now()));
        doThrow(new IllegalStateException("Falha sintética na emissão.")).when(jwt)
                .encode(argThat(p -> p.getClaims().getSubject().equals(titular.getId().toString())));
        try {
            trocarSenha(atual, SENHA, NOVA_SENHA).andExpect(status().isInternalServerError())
                    .andExpect(header().doesNotExist("Set-Cookie"));
        } finally {
            org.mockito.Mockito.reset(jwt);
        }

        for (var sessao : List.of(atual, outra)) {
            enviar(sessao.token().accessToken(), get(CONTA)).andExpect(status().isOk());
            assertThat(auth.refresh(sessao.refreshToken()).token().usuario().id()).isEqualTo(titular.getId());
        }
        assertThat(token(titular)).isNotBlank();
        assertThatThrownBy(() -> auth.login(new Login(titular.getEmail(), NOVA_SENHA)))
                .isInstanceOf(AutenticacaoException.class);
        assertThat(recuperacoes.findByEmpresaIdAndUsuarioId(titular.getEmpresaId(), titular.getId())).isPresent();
        assertThat(operacoes(titular)).isEmpty();
    }

    private ResultActions trocarSenha(SessaoEmitida sessao, String atual, String nova) throws Exception {
        return trocarSenha(sessao.token().accessToken(), sessao.refreshToken(), atual, nova);
    }

    private ResultActions trocarSenha(String bearer, String refresh, String atual, String nova) throws Exception {
        var origem = "http://localhost:4200";
        var cookie = new Cookie("__Host-bwserp-refresh", refresh);
        var bootstrap = mvc.perform(get("/api/v1/auth/csrf").header("Origin", origem).cookie(cookie))
                .andExpect(status().isOk()).andReturn().getResponse();
        var csrf = json.readTree(bootstrap.getContentAsString()).path("csrfToken").asString();
        return enviar(bearer, post(MinhaContaController.SENHA).header("Origin", origem)
                .header("X-CSRF-TOKEN", csrf).cookie(cookie, bootstrap.getCookie("__Host-bwserp-csrf")), troca(atual, nova));
    }

    @Test
    void conversaoConcorrenteMantemEmpresaAssinaturaEOperacoesEGravaCnpjUmaVez() throws Exception {
        var primeiro = titular("11144477735");
        var segundo = titular("52998224725");
        var produto = new PostgresFixtures(jdbc, primeiro.getEmpresaId(), primeiro.getId()).produto();
        String acesso1 = token(primeiro);
        String acesso2 = token(segundo);
        String assinatura1 = assinatura(primeiro);
        String assinatura2 = assinatura(segundo);
        enviar(acesso1, post(CONVERSAO), PJ.replace("01DE-35", "01DE-00"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("CNPJ_INVALIDO"));

        var status = concorrer(() -> executar(acesso1, CONVERSAO, PJ), () -> executar(acesso2, CONVERSAO, PJ));
        assertThat(status).containsExactlyInAnyOrder(200, 409);
        boolean primeiroConverteu = status.getFirst() == 200;
        String acessoVencedor = primeiroConverteu ? acesso1 : acesso2;
        String acessoPerdedor = primeiroConverteu ? acesso2 : acesso1;
        var vencedor = primeiroConverteu ? primeiro : segundo;
        var perdedor = primeiroConverteu ? segundo : primeiro;
        enviar(acessoVencedor, get(EMPRESA)).andExpect(status().isOk())
                .andExpect(jsonPath("$.pessoaJuridica").value(true))
                .andExpect(jsonPath("$.id").value(vencedor.getEmpresaId().toString()))
                .andExpect(jsonPath("$.cnpj").value("12ABC34501DE35"));
        enviar(acessoVencedor, get(CONTA)).andExpect(jsonPath("$.cpf").value(vencedor.getCpf()));
        enviar(acessoVencedor, post(CONVERSAO), PJ).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMPRESA_JA_PJ"));
        enviar(acessoPerdedor, post(CONVERSAO), PJ).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DOCUMENTO_DUPLICADO"));
        enviar(acessoPerdedor, get(EMPRESA)).andExpect(jsonPath("$.pessoaJuridica").value(false));
        assertThat(operacoes(vencedor)).containsExactly("CONVERSAO_PJ");
        assertThat(operacoes(perdedor)).isEmpty();
        assertThat(assinatura(primeiro)).isEqualTo(assinatura1);
        assertThat(assinatura(segundo)).isEqualTo(assinatura2);
        assertThat(jdbc.queryForObject("select empresa_id from produto where id = ?", UUID.class, produto))
                .isEqualTo(primeiro.getEmpresaId());
    }

    private Usuario titular(String cpf) {
        String email = novoEmail();
        cadastro.cadastrar(new Cadastro("Titular sintético", cpf, email, "11900000000", SENHA, false, null, null,
                new Endereco("01000-000", "Rua Sintética", "1", null, "Bairro", "Cidade", "SP"),
                DocumentosJuridicosFixture.manifestacoes()));
        var titular = usuarios.findByEmail(email).orElseThrow();
        jdbc.update("update empresa set ativo = true, ativacao_pendente = false where id = ?", titular.getEmpresaId());
        jdbc.update("""
                update assinatura set situacao = 'ATIVA', pago_ate = timestamptz '2100-01-01 UTC' where empresa_id = ?
                """, titular.getEmpresaId());
        return titular;
    }

    private Usuario usuario(UUID empresaId, Perfil perfil) {
        return usuarios.saveAndFlush(new Usuario(empresaId, "Nome sintético", novoEmail(), encoder.encode(SENHA),
                perfil, null));
    }

    private static String novoEmail() {
        return UUID.randomUUID() + "@example.invalid";
    }

    private String token(Usuario usuario) {
        return auth.login(new Login(usuario.getEmail(), SENHA)).token().accessToken();
    }

    private String assinatura(Usuario usuario) {
        return jdbc.queryForObject("select row_to_json(a)::text from assinatura a where empresa_id = ?", String.class,
                usuario.getEmpresaId());
    }

    private List<String> operacoes(Usuario usuario) {
        return jdbc.queryForList("select operacao from auditoria_cadastral where usuario_id = ? order by operacao",
                String.class, usuario.getId());
    }

    private int executar(String token, String rota, String dados) throws Exception {
        return enviar(token, post(rota), dados).andReturn().getResponse().getStatus();
    }

    private ResultActions enviar(String token, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + token));
    }

    private ResultActions enviar(String token, MockHttpServletRequestBuilder request, String dados) throws Exception {
        return enviar(token, request.contentType(MediaType.APPLICATION_JSON).content(dados));
    }

    private static String troca(String atual, String nova) {
        return "{\"senhaAtual\":\"%s\",\"novaSenha\":\"%s\"}".formatted(atual, nova);
    }

    private static <T> List<T> concorrer(Callable<T> primeiro, Callable<T> segundo) throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        var inicio = new CountDownLatch(2);
        try {
            var resultados = executor.invokeAll(List.<Callable<T>>of(
                    () -> executarJunto(inicio, primeiro), () -> executarJunto(inicio, segundo)), 20, TimeUnit.SECONDS);
            return List.of(resultados.get(0).get(), resultados.get(1).get());
        } finally {
            executor.shutdownNow();
            assertThat(executor.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
        }
    }

    private static <T> T executarJunto(CountDownLatch inicio, Callable<T> operacao) throws Exception {
        inicio.countDown();
        if (!inicio.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("O segundo worker de teste não iniciou.");
        }
        return operacao.call();
    }
}
