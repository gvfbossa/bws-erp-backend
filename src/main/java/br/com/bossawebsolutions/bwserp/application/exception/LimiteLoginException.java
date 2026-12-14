package br.com.bossawebsolutions.bwserp.application.exception;

/**
 * Proteção do caso de uso de login, sem dependência do transporte.
 */
public class LimiteLoginException extends RuntimeException {

    public LimiteLoginException() {
        super("Aguarde antes de tentar novamente.");
    }
}
