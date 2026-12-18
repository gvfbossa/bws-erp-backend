package br.com.bossawebsolutions.bwserp.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.bossawebsolutions.bwserp.application.dto.ContaPublicaDto.Endereco;
import br.com.bossawebsolutions.bwserp.application.dto.MinhaContaDto;
import br.com.bossawebsolutions.bwserp.application.dto.SessaoEmitida;
import br.com.bossawebsolutions.bwserp.application.exception.AutenticacaoException;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.domain.entity.Empresa;
import br.com.bossawebsolutions.bwserp.domain.entity.EnderecoCadastral;
import br.com.bossawebsolutions.bwserp.domain.entity.RecuperacaoSenha;
import br.com.bossawebsolutions.bwserp.domain.entity.Sessao;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.OperacaoCadastral;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.AuditoriaCadastralRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.EmpresaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.RecuperacaoSenhaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class MinhaContaServiceTest {

    private static final Instant AGORA = Instant.parse("2026-01-01T00:00:00Z");
    private static final String SENHA = "Senha1!sintetica";
    private static final String NOVA_SENHA = "Senha2!sintetica";
    private static final String REFRESH = "r".repeat(43);
    private static final String EMAIL = "teste@example.invalid";
    private static final Endereco ENDERECO = new Endereco("02000-000", "Rua Nova", "1", null, "Bairro", "Cidade", "sp");

    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final EmpresaRepository empresas = mock(EmpresaRepository.class);
    private final AuthService auth = mock(AuthService.class);
    private final RecuperacaoSenhaRepository recuperacoes = mock(RecuperacaoSenhaRepository.class);
    private final AuditoriaCadastralRepository auditoria = mock(AuditoriaCadastralRepository.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final MinhaContaService conta = new MinhaContaService(usuarios, empresas, auth, recuperacoes, auditoria,
            encoder, Clock.fixed(AGORA, ZoneOffset.UTC));

    @Test
    void adminSecundarioEIdentidadeDeOutraEmpresaSaoBarradosAntesDeConsultarEmpresa() {
        UUID empresa = UUID.randomUUID();
        var admin = new Usuario(empresa, "Admin", EMAIL, encoder.encode(SENHA), Perfil.ADMIN, null);
        var operador = bloquear(admin);
        when(usuarios.findByIdAndEmpresaId(operador.id(), empresa)).thenReturn(Optional.of(admin));
        assertThatThrownBy(() -> conta.consultarEmpresa(operador)).isInstanceOf(RegraException.class);
        assertThatThrownBy(() -> conta.atualizarEndereco(operador, ENDERECO)).isInstanceOf(RegraException.class);
        var outroTenant = new Operador(admin.getId(), UUID.randomUUID(), Perfil.ADMIN);
        assertThatThrownBy(() -> conta.consultar(outroTenant)).isInstanceOf(RegraException.class);
        verifyNoInteractions(empresas, auditoria);
    }

    @Test
    void titularDoCadastroProtegidoContraEdicaoAdministrativa() {
        var titular = titular(UUID.randomUUID());
        UUID admin = UUID.randomUUID();
        assertThatThrownBy(() -> titular.atualizar(null, null, false, admin)).isInstanceOf(RegraException.class);
        assertThatThrownBy(() -> titular.atualizar(null, Perfil.VENDEDOR, null, admin)).isInstanceOf(RegraException.class);
        assertThatThrownBy(() -> titular.atualizar("Outro nome", null, null, admin)).isInstanceOf(RegraException.class);
        assertThat(titular.isAtivo()).isTrue();
        assertThat(titular.isTitularContratacao()).isTrue();
    }

    @Test
    void dadosPessoaisAtualizamSomenteNomeETelefoneERegistramEvento() {
        var titular = titular(UUID.randomUUID());
        var op = bloquear(titular);
        var dados = conta.atualizar(op, new MinhaContaDto.EditarDadosPessoais(" Nome sintético ", "+55 (11) 99000-1234"));
        assertThat(dados.nome()).isEqualTo("Nome sintético");
        assertThat(dados.telefone()).isEqualTo("11990001234");
        assertThat(dados.cpf()).isEqualTo("01234567890");
        assertThat(dados.email()).isEqualTo(EMAIL);
        verify(auditoria).registrar(op.empresaId(), op.id(), OperacaoCadastral.DADOS_PESSOAIS, AGORA);
    }

    @Test
    void senhaIncorretaOuLongaNaoAlteraEstado() {
        var titular = titular(UUID.randomUUID());
        var op = bloquear(titular);
        var sessao = sessao(titular);
        assertThatThrownBy(() -> conta.trocarSenha(op, sessao.getId(), REFRESH,
                new MinhaContaDto.TrocarSenha("Outra1!senha", NOVA_SENHA)))
                .isInstanceOfSatisfying(RegraException.class, e -> assertThat(e.code).isEqualTo("SENHA_ATUAL_INVALIDA"));
        assertThatThrownBy(() -> conta.trocarSenha(op, sessao.getId(), REFRESH,
                new MinhaContaDto.TrocarSenha(SENHA, "Áá1!" + "é".repeat(36))))
                .isInstanceOfSatisfying(RegraException.class, e -> assertThat(e.code).isEqualTo("SENHA_INVALIDA"));
        assertThat(encoder.matches(SENHA, titular.getSenhaHash())).isTrue();
        verify(auth, never()).substituirSessaoAposTrocaDeSenha(any(), any());
        verifyNoInteractions(recuperacoes, auditoria);
    }

    @Test
    void senhaValidaRenovaSessaoEInvalidaRecuperacao() {
        var titular = titular(UUID.randomUUID());
        var op = bloquear(titular);
        var recuperacao = new RecuperacaoSenha(titular, "a".repeat(64), AGORA);
        when(recuperacoes.findByEmpresaIdAndUsuarioId(op.empresaId(), op.id())).thenReturn(Optional.of(recuperacao));

        var sessao = sessao(titular);
        var sucessora = new SessaoEmitida(null, "sucessor");
        when(auth.substituirSessaoAposTrocaDeSenha(titular, sessao)).thenReturn(sucessora);
        assertThat(conta.trocarSenha(op, sessao.getId(), REFRESH,
                new MinhaContaDto.TrocarSenha(SENHA, NOVA_SENHA))).isSameAs(sucessora);

        assertThat(encoder.matches(NOVA_SENHA, titular.getSenhaHash())).isTrue();
        verify(recuperacoes).delete(recuperacao);
        verify(auditoria).registrar(op.empresaId(), op.id(), OperacaoCadastral.TROCA_SENHA, AGORA);
    }

    @Test
    void sessaoInvalidaNaoAlteraSenhaNemRecuperacao() {
        var titular = titular(UUID.randomUUID());
        var op = bloquear(titular);
        var sid = UUID.randomUUID();
        when(auth.sessaoParaTrocaDeSenha(titular, sid, REFRESH))
                .thenThrow(new AutenticacaoException("NAO_AUTENTICADO", "Autenticação necessária."));
        assertThatThrownBy(() -> conta.trocarSenha(op, sid, REFRESH,
                new MinhaContaDto.TrocarSenha(SENHA, NOVA_SENHA))).isInstanceOf(AutenticacaoException.class);
        assertThat(encoder.matches(SENHA, titular.getSenhaHash())).isTrue();
        verifyNoInteractions(recuperacoes, auditoria);
    }

    private Sessao sessao(Usuario usuario) {
        var sessao = new Sessao(usuario.getEmpresaId(), usuario.getId(), AGORA);
        when(auth.sessaoParaTrocaDeSenha(usuario, sessao.getId(), REFRESH)).thenReturn(sessao);
        return sessao;
    }

    @Test
    void conversaoUsaEmpresaExistenteEPreservaEnderecoCpfETitular() {
        var empresa = Empresa.aguardandoAtivacao("Responsável sintético", null, null,
                new EnderecoCadastral("01000-000", "Rua", "1", null, "Bairro", "Cidade", "SP"));
        empresa.ativarCadastroPendente();
        var titular = titular(empresa.getId());
        var op = bloquear(titular);
        when(empresas.bloquear(op.empresaId())).thenReturn(Optional.of(empresa));
        conta.atualizarEndereco(op, ENDERECO);
        var dadosPj = new MinhaContaDto.ConverterParaPj(" Empresa sintética ", "12.abc.345/01de-35");

        var resultado = conta.converterParaPj(op, dadosPj);

        assertThat(resultado.id()).isEqualTo(op.empresaId());
        assertThat(resultado.cnpj()).isEqualTo("12ABC34501DE35");
        assertThat(resultado.endereco().cep()).isEqualTo("02000000");
        assertThat(empresa.getNome()).isEqualTo("Empresa sintética");
        assertThat(titular.getCpf()).isEqualTo("01234567890");
        assertThat(titular.isTitularContratacao()).isTrue();
        assertThatThrownBy(() -> conta.converterParaPj(op, dadosPj))
                .isInstanceOfSatisfying(RegraException.class, e -> assertThat(e.code).isEqualTo("EMPRESA_JA_PJ"));
        verify(auditoria).registrar(op.empresaId(), op.id(), OperacaoCadastral.ENDERECO, AGORA);
        verify(auditoria).registrar(op.empresaId(), op.id(), OperacaoCadastral.CONVERSAO_PJ, AGORA);
    }

    private Usuario titular(UUID empresaId) {
        return Usuario.responsavelCadastro(empresaId, "Responsável sintético", EMAIL, encoder.encode(SENHA),
                "01234567890", "11900000000");
    }

    private Operador bloquear(Usuario usuario) {
        var op = new Operador(usuario.getId(), usuario.getEmpresaId(), usuario.getPerfil());
        when(usuarios.bloquear(op.id(), op.empresaId())).thenReturn(Optional.of(usuario));
        return op;
    }
}
