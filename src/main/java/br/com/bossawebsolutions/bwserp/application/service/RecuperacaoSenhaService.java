package br.com.bossawebsolutions.bwserp.application.service;

import br.com.bossawebsolutions.bwserp.application.dto.ContaPublicaDto.Redefinicao;
import br.com.bossawebsolutions.bwserp.application.security.ContaPublicaLimiter;
import br.com.bossawebsolutions.bwserp.application.support.EmailRecuperacao;
import br.com.bossawebsolutions.bwserp.application.support.SenhaBcrypt;
import br.com.bossawebsolutions.bwserp.domain.entity.RecuperacaoSenha;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.RecuperacaoSenhaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.SessaoRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import jakarta.mail.MessagingException;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class RecuperacaoSenhaService {

    private static final Logger LOG = LoggerFactory.getLogger(RecuperacaoSenhaService.class);
    private final UsuarioRepository usuarios;
    private final RecuperacaoSenhaRepository recuperacoes;
    private final SessaoRepository sessoes;
    private final PasswordEncoder encoder;
    private final Clock clock;
    private final ContaPublicaLimiter limiter;
    private final EmailRecuperacao email;
    private final Executor executor;
    private final TransactionTemplate transacao;
    private final SecureRandom random = new SecureRandom();

    public RecuperacaoSenhaService(UsuarioRepository usuarios, RecuperacaoSenhaRepository recuperacoes,
            SessaoRepository sessoes, PasswordEncoder encoder, Clock clock, ContaPublicaLimiter limiter,
            EmailRecuperacao email, @Qualifier("executorRecuperacaoSenha") Executor executor,
            PlatformTransactionManager transactionManager) {
        this.usuarios = usuarios;
        this.recuperacoes = recuperacoes;
        this.sessoes = sessoes;
        this.encoder = encoder;
        this.clock = clock;
        this.limiter = limiter;
        this.email = email;
        this.executor = executor;
        this.transacao = new TransactionTemplate(transactionManager);
    }

    public void solicitar(String endereco) {
        String destino = UsuarioService.normalizar(endereco);
        if (!email.habilitado() || !limiter.permiteDestinatario(destino)) {
            return;
        }
        try {
            executor.execute(() -> emitirEEnviar(destino));
        } catch (RejectedExecutionException e) {
            // A resposta pública permanece genérica também quando os workers estão ocupados.
        }
    }

    private void emitirEEnviar(String destino) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        try {
            Boolean criado = transacao.execute(status -> emitir(destino, AuthService.digest(token)));
            if (Boolean.TRUE.equals(criado)) {
                email.enviar(destino, token);
            }
        } catch (MessagingException e) {
            LOG.warn("Falha na entrega SMTP de recuperação de senha.");
        } catch (RuntimeException e) {
            LOG.error("Falha assíncrona de recuperação de senha eventId={} tipo={}",
                    UUID.randomUUID(), e.getClass().getName());
        }
    }

    private boolean emitir(String destino, String digest) {
        var usuario = usuarios.bloquearPorEmail(destino).filter(u -> u.isAtivo() && u.getPerfil() != Perfil.SUPER_ADMIN);
        if (usuario.isEmpty()) {
            return false;
        }
        var titular = usuario.get();
        var agora = clock.instant();
        recuperacoes.findByEmpresaIdAndUsuarioId(titular.getEmpresaId(), titular.getId()).ifPresentOrElse(
                anterior -> anterior.renovar(digest, agora),
                () -> recuperacoes.save(new RecuperacaoSenha(titular, digest, agora)));
        return true;
    }

    @Transactional
    public void redefinir(Redefinicao dados) {
        SenhaBcrypt.validarLimite(dados.senha());
        if (!dados.token().matches("[A-Za-z0-9_-]{43}")) {
            throw tokenInvalido();
        }
        String digest = AuthService.digest(dados.token());
        // A leitura escalar localiza o titular; depois do lock é preciso reler o digest no escopo da empresa.
        UUID usuarioId = recuperacoes.usuarioDoToken(digest).orElseThrow(RecuperacaoSenhaService::tokenInvalido);
        var titular = usuarios.bloquearIdentidade(usuarioId).filter(u -> u.isAtivo() && u.getPerfil() != Perfil.SUPER_ADMIN)
                .orElseThrow(RecuperacaoSenhaService::tokenInvalido);
        var recuperacao = recuperacoes.findByEmpresaIdAndUsuarioIdAndDigest(titular.getEmpresaId(), usuarioId, digest)
                .orElseThrow(RecuperacaoSenhaService::tokenInvalido);
        var agora = clock.instant();
        if (!recuperacao.valida(agora)) {
            throw tokenInvalido();
        }
        titular.redefinirSenha(encoder.encode(dados.senha()));
        recuperacoes.delete(recuperacao);
        sessoes.revogarTodas(titular.getEmpresaId(), usuarioId, agora);
    }

    private static RegraException tokenInvalido() {
        return RegraException.validacao("TOKEN_RECUPERACAO_INVALIDO", "Token de recuperação inválido ou expirado.");
    }
}
