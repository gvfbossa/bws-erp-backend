package br.com.bossawebsolutions.bwserp.domain.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class DocumentosCadastraisTest {

    @ParameterizedTest
    @ValueSource(strings = {"012.345.678-90", "01234567890"})
    void cpfAceitaMascaraEPreservaZeroInicial(String entrada) {
        assertThat(DocumentosCadastrais.cpf(entrada)).isEqualTo("01234567890");
    }

    @ParameterizedTest
    @ValueSource(strings = {"01234567880", "01234567891", "111.111.111-11", "012.345.678-9A", "012-345-678-90"})
    void cpfRejeitaDigitosInvalidosRepeticaoEFormatoIncorreto(String entrada) {
        assertThatThrownBy(() -> DocumentosCadastrais.cpf(entrada)).isInstanceOfSatisfying(RegraException.class,
                erro -> assertThat(erro.code).isEqualTo("CPF_INVALIDO"));
    }

    @ParameterizedTest
    @CsvSource({
            "01.234.567/0001-95, 01234567000195",
            "01234567000195, 01234567000195",
            "12.ABC.345/01DE-35, 12ABC34501DE35",
            "12.abc.345/01de-35, 12ABC34501DE35",
            "12abc34501de35, 12ABC34501DE35"
    })
    void cnpjAceitaFormatoNumericoEOExemploAlfanumericoDaReceita(String entrada, String esperado) {
        assertThat(DocumentosCadastrais.cnpj(entrada)).isEqualTo(esperado);
    }

    @ParameterizedTest
    @ValueSource(strings = {"12.ABC.345/01DE-45", "12.ABC.345/01DE-36", "12ABC34501DE3S", "12ÁBC34501DE35",
            "01.234.567/0001-94", "00.000.000/0000-00", "12ABC34501DE-35"})
    void cnpjRejeitaDigitosInvalidosECaracteresForaDoFormato(String entrada) {
        assertThatThrownBy(() -> DocumentosCadastrais.cnpj(entrada)).isInstanceOfSatisfying(RegraException.class,
                erro -> assertThat(erro.code).isEqualTo("CNPJ_INVALIDO"));
    }
}
