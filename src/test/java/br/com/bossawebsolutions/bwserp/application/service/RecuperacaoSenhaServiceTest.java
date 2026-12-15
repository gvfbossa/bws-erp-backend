package br.com.bossawebsolutions.bwserp.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.bossawebsolutions.bwserp.application.dto.ContaPublicaDto.Redefinicao;
import br.com.bossawebsolutions.bwserp.application.security.ContaPublicaLimiter;
import br.com.bossawebsolutions.bwserp.application.support.EmailRecuperacao;
import br.com.bossawebsolutions.bwserp.domain.entity.RecuperacaoSenha;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.RecuperacaoSenhaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.SessaoRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import jakarta.mail.MessagingException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

@ExtendWith(OutputCaptureExtension.class)
class RecuperacaoSenhaServiceTest {

    private static final String ENDERECO = "sintetico@example.invalid";
    private static final String TOKEN = "A".repeat(43);
    private static final String NOVA_SENHA = "nova-senha-sintetica";
    private static final Instant AGORA = Instant.parse("2030-01-01T12:00:00Z");

    private final Clock clock = Clock.fixed(AGORA, ZoneOffset.UTC);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final RecuperacaoSenhaRepository recuperacoes = mock(RecuperacaoSenhaRepository.class);
    private final SessaoRepository sessoes = mock(SessaoRepository.class);
    private final EmailRecuperacao email = mock(EmailRecuperacao.class);
    private final PlatformTransactionManager transacoes = mock(PlatformTransactionManager.class);
    private final List<Runnable> trabalhos = new ArrayList<>();
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final RecuperacaoSenhaService service = new RecuperacaoSenhaService(usuarios, recuperacoes, sessoes,
            encoder, clock, new ContaPublicaLimiter(clock), email, trabalhos::add, transacoes);

    @Test
    void consultaAContaDepoisDaRespostaEEnviaSomenteAposCommitMesmoComFalhaSmtp(CapturedOutput saida) throws Exception {
        var usuario = usuario();
        var transacao = new SimpleTransactionStatus();
        when(email.habilitado()).thenReturn(true);
        when(usuarios.bloquearPorEmail(ENDERECO)).thenReturn(Optional.of(usuario));
        when(transacoes.getTransaction(any())).thenReturn(transacao);
        doThrow(new MessagingException("diagnostico-sintetico-privado " + ENDERECO))
                .when(email).enviar(anyString(), anyString());
        service.solicitar("SINTETICO@example.invalid");
        verifyNoInteractions(usuarios, recuperacoes, transacoes);
        assertThat(trabalhos).hasSize(1);
        trabalhos.getFirst().run();
        var ordem = inOrder(usuarios, recuperacoes, transacoes, email);
        ordem.verify(usuarios).bloquearPorEmail(ENDERECO);
        ordem.verify(recuperacoes).save(any(RecuperacaoSenha.class));
        ordem.verify(transacoes).commit(transacao);
        ordem.verify(email).enviar(eq(ENDERECO), anyString());
        assertThat(saida.getAll()).contains("Falha na entrega SMTP de recuperação de senha.")
                .doesNotContain(ENDERECO, "diagnostico-sintetico-privado");
    }

    @Test
    void solicitacaoDeContaAusenteOuInativaPassaPeloWorkerSemEmitirToken() throws Exception {
        when(email.habilitado()).thenReturn(true);
        var inativo = usuario();
        inativo.atualizar(null, null, false, null);
        when(usuarios.bloquearPorEmail(ENDERECO)).thenReturn(Optional.empty(), Optional.of(inativo));
        when(transacoes.getTransaction(any())).thenAnswer(invocacao -> new SimpleTransactionStatus());
        service.solicitar(ENDERECO);
        service.solicitar(ENDERECO);
        assertThat(trabalhos).hasSize(2);
        trabalhos.forEach(Runnable::run);
        verifyNoInteractions(recuperacoes);
        verify(email, never()).enviar(anyString(), anyString());
    }

    @Test
    void limiteDeDestinatarioUsaEmailNormalizadoAntesDaConsulta() {
        when(email.habilitado()).thenReturn(true);
        service.solicitar(ENDERECO);
        service.solicitar(ENDERECO);
        service.solicitar("SINTETICO@example.invalid");
        service.solicitar(ENDERECO);
        assertThat(trabalhos).hasSize(3);
        verifyNoInteractions(usuarios);
    }

    @Test
    void redefinicaoReleDigestSobLockDoTitularERevogaSessoesNoMesmoEscopo() {
        var usuario = usuario();
        var recuperacao = prepararRedefinicao(usuario, AGORA.minusSeconds(1799));

        service.redefinir(new Redefinicao(TOKEN, NOVA_SENHA));

        assertThat(encoder.matches(NOVA_SENHA, usuario.getSenhaHash())).isTrue();
        assertThat(usuario.getCreatedBy()).isNull();
        assertThat(usuario.getUpdatedBy()).isEqualTo(usuario.getId());
        var ordem = inOrder(usuarios, recuperacoes, sessoes);
        ordem.verify(recuperacoes).usuarioDoToken(AuthService.digest(TOKEN));
        ordem.verify(usuarios).bloquearIdentidade(usuario.getId());
        ordem.verify(recuperacoes).findByEmpresaIdAndUsuarioIdAndDigest(usuario.getEmpresaId(), usuario.getId(),
                AuthService.digest(TOKEN));
        ordem.verify(recuperacoes).delete(recuperacao);
        ordem.verify(sessoes).revogarTodas(usuario.getEmpresaId(), usuario.getId(), AGORA);
    }

    @Test
    void digestSubstituidoOuConsumidoEnquantoAguardavaLockNaoRedefineSenha() {
        var usuario = usuario();
        String digest = AuthService.digest(TOKEN);
        when(recuperacoes.usuarioDoToken(digest)).thenReturn(Optional.of(usuario.getId()));
        when(usuarios.bloquearIdentidade(usuario.getId())).thenReturn(Optional.of(usuario));
        assertThatThrownBy(() -> service.redefinir(new Redefinicao(TOKEN, NOVA_SENHA)))
                .isInstanceOfSatisfying(RegraException.class,
                        erro -> assertThat(erro.code).isEqualTo("TOKEN_RECUPERACAO_INVALIDO"));
        assertThat(encoder.matches(NOVA_SENHA, usuario.getSenhaHash())).isFalse();
        verify(recuperacoes, never()).delete(any());
        verifyNoInteractions(sessoes);
    }

    @Test
    void expiracaoNoLimiteRejeitaSemAlterarSenhaOuSessoes() {
        var usuario = usuario();
        prepararRedefinicao(usuario, AGORA.minusSeconds(1800));
        assertThatThrownBy(() -> service.redefinir(new Redefinicao(TOKEN, NOVA_SENHA)))
                .isInstanceOfSatisfying(RegraException.class,
                        erro -> assertThat(erro.code).isEqualTo("TOKEN_RECUPERACAO_INVALIDO"));
        assertThat(encoder.matches(NOVA_SENHA, usuario.getSenhaHash())).isFalse();
        verify(recuperacoes, never()).delete(any());
        verifyNoInteractions(sessoes);
    }

    @Test
    void senhaAcimaDeSetentaEDoisBytesFalhaAntesDeConsultarDigest() {
        assertThatThrownBy(() -> service.redefinir(new Redefinicao(TOKEN, "é".repeat(37))))
                .isInstanceOfSatisfying(RegraException.class,
                        erro -> assertThat(erro.code).isEqualTo("SENHA_INVALIDA"));
        verifyNoInteractions(usuarios, recuperacoes, sessoes);
    }

    private RecuperacaoSenha prepararRedefinicao(Usuario usuario, Instant emissao) {
        String digest = AuthService.digest(TOKEN);
        var recuperacao = new RecuperacaoSenha(usuario, digest, emissao);
        when(recuperacoes.usuarioDoToken(digest)).thenReturn(Optional.of(usuario.getId()));
        when(usuarios.bloquearIdentidade(usuario.getId())).thenReturn(Optional.of(usuario));
        when(recuperacoes.findByEmpresaIdAndUsuarioIdAndDigest(usuario.getEmpresaId(), usuario.getId(), digest))
                .thenReturn(Optional.of(recuperacao));
        return recuperacao;
    }

    private Usuario usuario() {
        return new Usuario(UUID.randomUUID(), "Operador sintético", ENDERECO, encoder.encode("senha-inicial-sintetica"),
                Perfil.VENDEDOR, null);
    }
}
