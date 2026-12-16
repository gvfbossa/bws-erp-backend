package br.com.bossawebsolutions.bwserp.application.dto;

import java.time.Instant;
import java.util.UUID;

public final class StripeDados {

    public static final long PRECO_CENTAVOS = 990;
    public static final String MOEDA = "brl";

    private StripeDados() {
    }

    public record Sessao(String id, UUID tentativa, UUID empresa, String cliente, String assinatura,
            String preco, String estado, String url, Instant expiraEm) {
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
