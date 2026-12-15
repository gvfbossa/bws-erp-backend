package br.com.bossawebsolutions.bwserp.application.exception;

public class LimiteContaPublicaException extends RuntimeException {

    public LimiteContaPublicaException() {
        super("Limite de solicitações excedido. Tente novamente mais tarde.");
    }
}
