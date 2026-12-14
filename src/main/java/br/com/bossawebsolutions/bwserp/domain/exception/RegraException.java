package br.com.bossawebsolutions.bwserp.domain.exception;

import br.com.bossawebsolutions.bwserp.domain.enums.TipoFalha;
import java.util.Objects;

public class RegraException extends RuntimeException {

    public final TipoFalha tipo;

    public final String code;

    public RegraException(TipoFalha tipo, String code, String detail) {
        super(detail);
        this.tipo = Objects.requireNonNull(tipo);
        this.code = Objects.requireNonNull(code);
    }

    public static RegraException validacao(String code, String detail) {
        return new RegraException(TipoFalha.VALIDACAO, code, detail);
    }

    public static RegraException conflito(String code, String detail) {
        return new RegraException(TipoFalha.CONFLITO, code, detail);
    }

    public static RegraException ausente() {
        return new RegraException(TipoFalha.NAO_ENCONTRADO, "NAO_ENCONTRADO", "Registro não encontrado.");
    }

    public static RegraException proibido() {
        return new RegraException(TipoFalha.ACESSO_NEGADO, "ACESSO_NEGADO", "Operação não permitida.");
    }
}
