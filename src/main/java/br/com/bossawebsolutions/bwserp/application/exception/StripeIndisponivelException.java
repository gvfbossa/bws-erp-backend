package br.com.bossawebsolutions.bwserp.application.exception;

public class StripeIndisponivelException extends RuntimeException {

    public StripeIndisponivelException() {
        super("Cobrança temporariamente indisponível.");
    }
}
