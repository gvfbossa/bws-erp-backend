package br.com.bossawebsolutions.bwserp.config;

import static org.assertj.core.api.Assertions.*;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSObject;
import com.nimbusds.jose.Payload;
import com.nimbusds.jose.crypto.MACSigner;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;

class SegurancaConfigTest {

    private final SegurancaConfig config = new SegurancaConfig();

    private final Instant agora = Instant.parse("2030-01-01T12:00:00Z");

    private final Clock clock = Clock.fixed(agora, ZoneOffset.UTC);

    private final SecretKeySpec chave = config.jwtKey("QUJDREVGR0hJSktMTU5PUFFSU1RVVldYWVowMTIzNDU2Nzg=");

    private final JwtEncoder encoder = config.jwtEncoder(chave);

    private final JwtDecoder decoder = config.jwtDecoder(chave, clock);

    private JwtClaimsSet.Builder claims() {
        return JwtClaimsSet.builder().issuer("bwserp").audience(List.of("bwserp-api"))
                .subject("00000000-0000-0000-0000-000000000001")
                .claim("sid", "00000000-0000-0000-0000-000000000002").issuedAt(agora.minusSeconds(20));
    }

    private String assinar(JwtClaimsSet.Builder claims, JwtEncoder emissor) {
        return emissor.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims.build()))
                .getTokenValue();
    }

    @Test
    void exigeExpiracao() {
        String token = assinar(claims(), encoder);
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @ParameterizedTest
    @ValueSource(longs = { -1, 0 })
    void rejeitaExpiradoEInstanteExatoDeExpiracao(long segundos) {
        String token = assinar(claims().expiresAt(agora.plusSeconds(segundos)), encoder);
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @ParameterizedTest
    @ValueSource(longs = { 1, 900 })
    void aceitaAntesDaExpiracaoSemToleranciaAdicional(long segundos) {
        String token = assinar(claims().expiresAt(agora.plusSeconds(segundos)), encoder);
        assertThat(decoder.decode(token).getExpiresAt()).isEqualTo(agora.plusSeconds(segundos));
    }

    @Test
    void preservaNotBeforeFuturoESeuLimiteExato() {
        String futuro = assinar(claims().notBefore(agora.plusSeconds(1)).expiresAt(agora.plusSeconds(900)), encoder);
        assertThatThrownBy(() -> decoder.decode(futuro)).isInstanceOf(JwtException.class);
        String atual = assinar(claims().notBefore(agora).expiresAt(agora.plusSeconds(900)), encoder);
        assertThat(decoder.decode(atual).getNotBefore()).isEqualTo(agora);
    }

    @Test
    void rejeitaAssinaturaDeOutraChave() {
        byte[] outraChave = new byte[32];
        Arrays.fill(outraChave, (byte) 7);
        var outroEncoder = config.jwtEncoder(new SecretKeySpec(outraChave, "HmacSHA256"));
        String token = assinar(claims().expiresAt(agora.plusSeconds(900)), outroEncoder);
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "outro-emissor")
    void rejeitaEmissorIncorretoOuAusente(String emissor) {
        var claims = claims().expiresAt(agora.plusSeconds(900));
        claims.claims(valores -> valores.remove("iss"));
        if (emissor != null) {
            claims.issuer(emissor);
        }
        String token = assinar(claims, encoder);
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = "outra-api")
    void rejeitaAudienciaIncorretaOuAusente(String audiencia) {
        var claims = claims().expiresAt(agora.plusSeconds(900));
        claims.claims(valores -> valores.remove("aud"));
        if (audiencia != null) {
            claims.audience(List.of(audiencia));
        }
        String token = assinar(claims, encoder);
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void rejeitaExpiracaoMalformada() throws JOSEException {
        var token = new JWSObject(new JWSHeader(JWSAlgorithm.HS256),
                new Payload("{\"iss\":\"bwserp\",\"aud\":\"bwserp-api\",\"exp\":\"invalida\"}"));
        token.sign(new MACSigner(chave.getEncoded()));
        String serializado = token.serialize();
        assertThatThrownBy(() -> decoder.decode(serializado)).isInstanceOf(JwtException.class);
    }

    @Test
    void bcryptRealMantemCustoDozeEVerificacaoDaSenha() {
        var encoder = config.passwordEncoder();
        String senha = "senha-exclusivamente-sintetica";
        String hash = encoder.encode(senha);
        // A asserção booleana evita imprimir o hash mesmo em falha de teste.
        assertThat(hash.startsWith("$2a$12$")).isTrue();
        assertThat(encoder.matches(senha, hash)).isTrue();
        assertThat(encoder.matches("outra-senha-sintetica", hash)).isFalse();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { " ", "invalido", "1-1-1-1-1", "00000000-0000-0000-0000-00000000000x" })
    void rejeitaSubjectAusenteVazioOuUuidInvalido(String subject) {
        var claims = claims().expiresAt(agora.plusSeconds(900));
        claims.claims(valores -> valores.remove("sub"));
        if (subject != null) {
            claims.claim("sub", subject);
        }
        String token = assinar(claims, encoder);
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void aceitaSubjectUuidValidoInclusiveHexadecimalMaiusculo() {
        String subject = "AAAAAAAA-BBBB-CCCC-DDDD-EEEEEEEEEEEE";
        String token = assinar(claims().subject(subject).expiresAt(agora.plusSeconds(900)), encoder);
        assertThat(decoder.decode(token).getSubject()).isEqualTo(subject);
    }
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"invalido", "1-1-1-1-1"})
    void rejeitaSidAusenteOuInvalido(String sid) {
        var builder = claims().expiresAt(agora.plusSeconds(900));
        builder.claims(values -> values.remove("sid"));
        if (sid != null) {
            builder.claim("sid", sid);
        }
        String token = assinar(builder, encoder);
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void sidComTipoJsonIncorretoEhFalhaDeToken() {
        for (Object sid : List.of(123, List.of("sid-invalido"))) {
            String token = assinar(claims().expiresAt(agora.plusSeconds(900)).claim("sid", sid), encoder);
            assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
        }
    }

}
