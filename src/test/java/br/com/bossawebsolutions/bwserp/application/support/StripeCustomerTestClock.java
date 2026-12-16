package br.com.bossawebsolutions.bwserp.application.support;

import br.com.bossawebsolutions.bwserp.application.exception.StripeIndisponivelException;
import com.stripe.exception.StripeException;
import com.stripe.model.Customer;
import com.stripe.model.StripeObject;
import com.stripe.model.StripeSearchResult;
import com.stripe.net.ApiMode;
import com.stripe.net.ApiResource.RequestMethod;
import com.stripe.net.BaseAddress;
import com.stripe.net.RequestOptions;
import com.stripe.net.StripeResponseGetter;
import java.io.InputStream;
import java.lang.reflect.Type;
import java.util.HashMap;
import java.util.Map;

final class StripeCustomerTestClock implements StripeResponseGetter {

    private final StripeResponseGetter provedor;
    private final String relogio;

    StripeCustomerTestClock(StripeResponseGetter provedor, String relogio) {
        this.provedor = provedor;
        this.relogio = relogio;
    }

    @Override
    public <T extends StripeObject> T request(BaseAddress base, RequestMethod metodo, String caminho,
            Map<String, Object> parametros, Type tipo, RequestOptions opcoes, ApiMode modo) throws StripeException {
        if (metodo == RequestMethod.POST && "/v1/customers".equals(caminho)) {
            parametros = new HashMap<>(parametros);
            parametros.put("test_clock", relogio);
        }
        T resposta = provedor.request(base, metodo, caminho, parametros, tipo, opcoes, modo);
        if (resposta instanceof Customer cliente) {
            validarRelogio(cliente);
        } else if ("/v1/customers/search".equals(caminho) && resposta instanceof StripeSearchResult<?> busca) {
            for (Object resultado : busca.getData()) {
                if (!(resultado instanceof Customer cliente)) {
                    throw new StripeIndisponivelException();
                }
                validarRelogio(cliente);
            }
        }
        return resposta;
    }

    private void validarRelogio(Customer cliente) {
        if (!Boolean.FALSE.equals(cliente.getLivemode()) || !relogio.equals(cliente.getTestClock())) {
            throw new StripeIndisponivelException();
        }
    }

    @Override
    public InputStream requestStream(BaseAddress base, RequestMethod metodo, String caminho,
            Map<String, Object> parametros, RequestOptions opcoes, ApiMode modo) {
        throw new UnsupportedOperationException("O provedor simulado não usa streaming.");
    }
}
