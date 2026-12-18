package br.com.bossawebsolutions.bwserp.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.bossawebsolutions.bwserp.application.dto.ContaPublicaDto.Cadastro;
import br.com.bossawebsolutions.bwserp.application.dto.ContaPublicaDto.Endereco;
import br.com.bossawebsolutions.bwserp.domain.entity.Assinatura;
import br.com.bossawebsolutions.bwserp.domain.entity.Empresa;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.AssinaturaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.EmpresaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class CadastroEmpresaServiceTest {

    private static final String EMAIL = "sintetico@example.invalid";
    private static final String SENHA = "Senha1!cadastro";
    private final EmpresaRepository empresas = mock(EmpresaRepository.class);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final AssinaturaRepository assinaturas = mock(AssinaturaRepository.class);

    private final CadastroEmpresaService cadastro = new CadastroEmpresaService(empresas, usuarios, encoder, assinaturas,
            mock(DocumentosJuridicosService.class));

    @BeforeEach
    void prepararPersistencia() {
        when(assinaturas.save(any(Assinatura.class))).thenAnswer(invocacao -> invocacao.getArgument(0));
        when(usuarios.saveAndFlush(any(Usuario.class))).thenAnswer(invocacao -> invocacao.getArgument(0));
    }

    @Test
    void cadastraPfComNomeDoResponsavelEAdminVinculadoAoTenantPendente() {
        when(empresas.save(any(Empresa.class))).thenAnswer(invocacao -> invocacao.getArgument(0));
        cadastro.cadastrar(dados(SENHA));
        var empresa = ArgumentCaptor.forClass(Empresa.class);
        var usuario = ArgumentCaptor.forClass(Usuario.class);
        verify(empresas).save(empresa.capture());
        verify(usuarios).saveAndFlush(usuario.capture());
        assertThat(empresa.getValue().isAtivo()).isFalse();
        assertThat(empresa.getValue().isAtivacaoPendente()).isTrue();
        var assinatura = ArgumentCaptor.forClass(Assinatura.class);
        verify(assinaturas).save(assinatura.capture());
        assertThat(assinatura.getValue().getEmpresa().getId()).isEqualTo(empresa.getValue().getId());
        assertThat(assinatura.getValue().getModalidade().name()).isEqualTo("COMERCIAL");
        assertThat(assinatura.getValue().estado().situacao().name()).isEqualTo("PENDENTE_PAGAMENTO");
        assertThat(empresa.getValue().getNome()).isEqualTo("Pessoa Responsável Sintética");
        assertThat(empresa.getValue().getRazaoSocial()).isNull();
        assertThat(empresa.getValue().getCnpj()).isNull();
        assertThat(empresa.getValue().getEnderecoCadastral().getCep()).isEqualTo("01000000");
        assertThat(empresa.getValue().getEnderecoCadastral().getUf()).isEqualTo("SP");
        assertThat(usuario.getValue().getEmpresaId()).isEqualTo(empresa.getValue().getId());
        assertThat(usuario.getValue().getEmail()).isEqualTo(EMAIL);
        assertThat(usuario.getValue().getPerfil()).isEqualTo(Perfil.ADMIN);
        assertThat(usuario.getValue().isTitularContratacao()).isTrue();
        assertThat(usuario.getValue().getCpf()).isEqualTo("01234567890");
        assertThat(usuario.getValue().getTelefone()).isEqualTo("11900000000");
        assertThat(encoder.matches(SENHA, usuario.getValue().getSenhaHash())).isTrue();
    }

    @Test
    void cadastraPjComRazaoSocialECnpjNormalizados() {
        when(empresas.save(any(Empresa.class))).thenAnswer(invocacao -> invocacao.getArgument(0));
        cadastro.cadastrar(dados(SENHA, true, " Empresa Sintética Ltda. ", "12.abc.345/01de-35", endereco("sp")));
        var empresa = ArgumentCaptor.forClass(Empresa.class);
        verify(empresas).save(empresa.capture());
        assertThat(empresa.getValue().getNome()).isEqualTo("Empresa Sintética Ltda.");
        assertThat(empresa.getValue().getRazaoSocial()).isEqualTo("Empresa Sintética Ltda.");
        assertThat(empresa.getValue().getCnpj()).isEqualTo("12ABC34501DE35");
        assertThat(empresa.getValue().getEnderecoCadastral().getCep()).isEqualTo("01000000");
    }

    @Test
    void emailDuplicadoNaoCriaEmpresa() {
        when(usuarios.existsByEmail(EMAIL)).thenReturn(true);
        assertThatThrownBy(() -> cadastro.cadastrar(dados(SENHA)))
                .isInstanceOfSatisfying(RegraException.class, erro -> assertThat(erro.code).isEqualTo("EMAIL_DUPLICADO"));
        verifyNoInteractions(empresas);
    }

    @Test
    void senhaAcimaDoLimiteUtf8NaoCriaEmpresa() {
        assertThatThrownBy(() -> cadastro.cadastrar(dados("é".repeat(37))))
                .isInstanceOfSatisfying(RegraException.class, erro -> assertThat(erro.code).isEqualTo("SENHA_INVALIDA"));
        verifyNoInteractions(usuarios, empresas);
    }

    @Test
    void cpfDuplicadoNaoCriaEmpresa() {
        when(usuarios.existsByCpf("01234567890")).thenReturn(true);
        assertThatThrownBy(() -> cadastro.cadastrar(dados(SENHA))).isInstanceOfSatisfying(RegraException.class,
                erro -> assertThat(erro.code).isEqualTo("DOCUMENTO_DUPLICADO"));
        verifyNoInteractions(empresas);
    }

    @Test
    void cnpjDuplicadoNormalizadoNaoCriaOutroTenant() {
        when(empresas.existsByCnpj("12ABC34501DE35")).thenReturn(true);
        assertThatThrownBy(() -> cadastro.cadastrar(
                dados(SENHA, true, "Empresa Sintética Ltda.", "12.abc.345/01de-35", endereco("SP"))))
                .isInstanceOfSatisfying(RegraException.class, erro -> assertThat(erro.code).isEqualTo("DOCUMENTO_DUPLICADO"));
        verify(empresas, never()).save(any(Empresa.class));
    }

    @ParameterizedTest
    @MethodSource("dadosInvalidos")
    void validaDadosCadastraisAntesDeAcessarRepositorios(Cadastro dadosInvalidos, String codigo) {
        assertThatThrownBy(() -> cadastro.cadastrar(dadosInvalidos)).isInstanceOfSatisfying(RegraException.class,
                erro -> assertThat(erro.code).isEqualTo(codigo));
        verifyNoInteractions(usuarios, empresas);
    }

    private static Stream<Arguments> dadosInvalidos() {
        return Stream.of(
                Arguments.of(dados(SENHA, true, "Empresa Sintética Ltda.", null, endereco("SP")),
                        "DADOS_EMPRESARIAIS_OBRIGATORIOS"),
                Arguments.of(dados(SENHA, true, " ", "12ABC34501DE35", endereco("SP")),
                        "DADOS_EMPRESARIAIS_OBRIGATORIOS"),
                Arguments.of(dados(SENHA, false, null, "12ABC34501DE35", endereco("SP")),
                        "DADOS_EMPRESARIAIS_INDEVIDOS"),
                Arguments.of(dados(SENHA, null, "Empresa Sintética Ltda.", null, endereco("SP")),
                        "DADOS_EMPRESARIAIS_INDEVIDOS"),
                Arguments.of(dados(SENHA, true, "Empresa Sintética Ltda.", "12ABC34501DE36", endereco("SP")),
                        "CNPJ_INVALIDO"),
                Arguments.of(dados(SENHA, false, null, null, endereco("ZZ")), "UF_INVALIDA"),
                Arguments.of(new Cadastro("Pessoa Responsável Sintética", "012.345.678-90", EMAIL,
                        "+44 (11) 90000-0000", SENHA, false, null, null, endereco("SP"), null), "TELEFONE_INVALIDO"),
                Arguments.of(new Cadastro("Pessoa Responsável Sintética", "012.345.678-90", EMAIL,
                        "11900000000", SENHA, false, null, null,
                        new Endereco("0100-000", "Rua Sintética", "S/N", null, "Centro", "Cidade Sintética", "SP"), null),
                        "CEP_INVALIDO"));
    }

    private static Cadastro dados(String senha) {
        return dados(senha, null, null, null, endereco("sp"));
    }

    private static Cadastro dados(String senha, Boolean pj, String razaoSocial, String cnpj, Endereco endereco) {
        return new Cadastro("Pessoa Responsável Sintética", "012.345.678-90", "SINTETICO@example.invalid",
                "+55 (11) 90000-0000", senha, pj, razaoSocial, cnpj, endereco, null);
    }

    private static Endereco endereco(String uf) {
        return new Endereco("01000-000", "Rua Sintética", "S/N", null, "Centro", "Cidade Sintética", uf);
    }
}
