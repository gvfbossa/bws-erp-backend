package br.com.bossawebsolutions.bwserp.application.support;

import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.net.URI;
import java.util.Properties;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class EmailRecuperacao {

    private final Session session;
    private final String host;
    private final int porta;
    private final String usuario;
    private final String senha;
    private final InternetAddress remetente;
    private final URI urlPublica;

    public EmailRecuperacao(@Value("${bwserp.smtp.host:}") String host,
            @Value("${bwserp.smtp.porta:587}") int porta,
            @Value("${bwserp.smtp.usuario:}") String usuario,
            @Value("${bwserp.smtp.senha:}") String senha,
            @Value("${bwserp.smtp.remetente:}") String remetente,
            @Value("${bwserp.recuperacao.url-publica:}") String urlPublica) {
        this.host = host.strip();
        this.porta = porta;
        this.usuario = usuario.isEmpty() ? null : usuario;
        this.senha = senha.isEmpty() ? null : senha;
        if (!habilitado()) {
            this.remetente = null;
            this.urlPublica = null;
            this.session = null;
            return;
        }

        this.urlPublica = validarUrl(urlPublica);
        try {
            this.remetente = new InternetAddress(remetente, true);
            this.remetente.validate();
        } catch (MessagingException e) {
            throw configuracaoInvalida();
        }
        if (porta < 1 || porta > 65535 || usuario.isEmpty() != senha.isEmpty()) {
            throw configuracaoInvalida();
        }

        var propriedades = new Properties();
        propriedades.setProperty("mail.smtp.auth", Boolean.toString(this.usuario != null));
        propriedades.setProperty("mail.smtp.starttls.enable", "true");
        propriedades.setProperty("mail.smtp.starttls.required", "true");
        propriedades.setProperty("mail.smtp.ssl.checkserveridentity", "true");
        propriedades.setProperty("mail.smtp.connectiontimeout", "3000");
        propriedades.setProperty("mail.smtp.timeout", "5000");
        propriedades.setProperty("mail.smtp.writetimeout", "5000");
        propriedades.setProperty("mail.smtp.quitwait", "false");
        this.session = Session.getInstance(propriedades);
    }

    public boolean habilitado() {
        return !host.isEmpty();
    }

    public void enviar(String destinatario, String token) throws MessagingException {
        var mensagem = new MimeMessage(session);
        mensagem.setFrom(remetente);
        mensagem.setRecipient(Message.RecipientType.TO, new InternetAddress(destinatario, true));
        mensagem.setSubject("Gerencie+Fácil — recuperação de senha", "UTF-8");
        mensagem.setText("Use o link abaixo para redefinir sua senha em até 30 minutos. "
                + "Se você não solicitou a alteração, ignore esta mensagem.\n\n"
                + urlPublica.toASCIIString() + "#token=" + token, "UTF-8");
        mensagem.saveChanges();
        try (Transport transporte = session.getTransport("smtp")) {
            transporte.connect(host, porta, usuario, senha);
            transporte.sendMessage(mensagem, mensagem.getAllRecipients());
        }
    }

    private static URI validarUrl(String valor) {
        try {
            URI url = URI.create(valor);
            if (url.getHost() != null && url.getRawUserInfo() == null
                    && url.getRawQuery() == null && url.getRawFragment() == null
                    && ("https".equalsIgnoreCase(url.getScheme())
                    || ("http".equalsIgnoreCase(url.getScheme())
                    && Set.of("localhost", "127.0.0.1", "[::1]").contains(url.getHost())))) {
                return url;
            }
        } catch (IllegalArgumentException e) {
            throw configuracaoInvalida();
        }
        throw configuracaoInvalida();
    }

    private static IllegalStateException configuracaoInvalida() {
        return new IllegalStateException("Configuração de SMTP ou da URL pública de recuperação inválida.");
    }
}
