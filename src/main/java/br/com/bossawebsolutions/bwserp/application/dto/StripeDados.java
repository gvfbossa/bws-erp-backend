package br.com.bossawebsolutions.bwserp.application.dto;

import br.com.bossawebsolutions.bwserp.domain.enums.ModoCheckout;
import java.time.Instant;
import java.util.UUID;

public final class StripeDados {

    public static final long PRECO_CENTAVOS = 990;
    public static final String MOEDA = "brl";

    private StripeDados() {
    }

    public record Sessao(String id, UUID tentativa, UUID empresa, String cliente, String assinatura,
            String preco, String estado, String url, Instant expiraEm, ModoCheckout modo, String clientSecret) {

        public Sessao(String id, UUID tentativa, UUID empresa, String cliente, String assinatura,
                String preco, String estado, String url, Instant expiraEm) {
            this(id, tentativa, empresa, cliente, assinatura, preco, estado, url, expiraEm, ModoCheckout.HOSPEDADO, null);
        }

        @Override
        public String toString() {
            return "StripeDados.Sessao[estado=" + estado + ", modo=" + modo + "]";
        }
    }

    public record Assinatura(String id, UUID tentativa, UUID empresa, String cliente, String preco,
            String estado, String ultimaFatura, Instant cancelamento, Instant encerramento, boolean encerradaPorInadimplencia) {
    }

    public record Cobertura(String fatura, Instant inicio, Instant fim) {
    }

    public record Ciclo(Cobertura cobertura, boolean inadimplente) {
    }

    public record Evento(String id, String tipo, String objetoId) {
    }
}
