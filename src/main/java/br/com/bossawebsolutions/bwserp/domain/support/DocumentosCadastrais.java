package br.com.bossawebsolutions.bwserp.domain.support;

import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import java.util.Locale;
import java.util.regex.Pattern;

public final class DocumentosCadastrais {

    private static final Pattern FORMATO_CPF = Pattern.compile("[0-9]{11}|[0-9]{3}\\.[0-9]{3}\\.[0-9]{3}-[0-9]{2}");
    private static final Pattern FORMATO_CNPJ = Pattern.compile(
            "[A-Z0-9]{12}[0-9]{2}|[A-Z0-9]{2}\\.[A-Z0-9]{3}\\.[A-Z0-9]{3}/[A-Z0-9]{4}-[0-9]{2}",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern DIGITOS_IGUAIS = Pattern.compile("([0-9])\\1+");

    private DocumentosCadastrais() {
    }

    public static String cpf(String entrada) {
        String formato = entrada.strip();
        if (!FORMATO_CPF.matcher(formato).matches()) {
            throw cpfInvalido();
        }
        String cpf = formato.replace(".", "").replace("-", "");
        if (DIGITOS_IGUAIS.matcher(cpf).matches()
                || cpf.charAt(9) != digitoCpf(cpf, 9)
                || cpf.charAt(10) != digitoCpf(cpf, 10)) {
            throw cpfInvalido();
        }
        return cpf;
    }

    public static String cnpj(String entrada) {
        String formato = entrada.strip();
        if (!FORMATO_CNPJ.matcher(formato).matches()) {
            throw cnpjInvalido();
        }
        String cnpj = formato.replace(".", "").replace("/", "").replace("-", "").toUpperCase(Locale.ROOT);
        if (DIGITOS_IGUAIS.matcher(cnpj).matches()
                || cnpj.charAt(12) != digitoCnpj(cnpj, 12)
                || cnpj.charAt(13) != digitoCnpj(cnpj, 13)) {
            throw cnpjInvalido();
        }
        return cnpj;
    }

    private static char digitoCpf(String cpf, int tamanho) {
        int soma = 0;
        for (int i = 0; i < tamanho; i++) {
            soma += (cpf.charAt(i) - '0') * (tamanho + 1 - i);
        }
        return digitoModulo11(soma);
    }

    private static char digitoCnpj(String cnpj, int tamanho) {
        int soma = 0;
        for (int i = 0; i < tamanho; i++) {
            int peso = 2 + (tamanho - 1 - i) % 8;
            // Valor ASCII menos 48 para os números e letras do formato oficial.
            soma += (cnpj.charAt(i) - '0') * peso;
        }
        return digitoModulo11(soma);
    }

    private static char digitoModulo11(int soma) {
        int resto = soma % 11;
        return (char) ('0' + (resto < 2 ? 0 : 11 - resto));
    }

    private static RegraException cpfInvalido() {
        return RegraException.validacao("CPF_INVALIDO", "Informe um CPF válido.");
    }

    private static RegraException cnpjInvalido() {
        return RegraException.validacao("CNPJ_INVALIDO", "Informe um CNPJ válido.");
    }
}
