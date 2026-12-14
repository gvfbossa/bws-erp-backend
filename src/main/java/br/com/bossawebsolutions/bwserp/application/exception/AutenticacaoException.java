package br.com.bossawebsolutions.bwserp.application.exception;

/**
 * Falha de autenticação; o adaptador web decide a representação HTTP.
 */
public class AutenticacaoException extends RuntimeException {

    public final String code;

    public AutenticacaoException(String code, String detail) {
        super(detail);
        this.code = code;
    }
}
