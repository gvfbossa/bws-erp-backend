package br.com.bossawebsolutions.bwserp.application.security;

import br.com.bossawebsolutions.bwserp.application.exception.LimiteContaPublicaException;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import org.springframework.stereotype.Component;

@Component
public class ContaPublicaLimiter {

    private static final int CAPACIDADE = 10_000;
    private final Clock clock;
    private final Limite cadastro = new Limite(5, Duration.ofMinutes(15));
    private final Limite solicitacao = new Limite(10, Duration.ofMinutes(15));
    private final Limite redefinicao = new Limite(10, Duration.ofMinutes(15));
    private final Limite destinatario = new Limite(3, Duration.ofMinutes(30));

    public ContaPublicaLimiter(Clock clock) {
        this.clock = clock;
    }

    public void verificarCadastro(String ip) {
        verificarOrigem(cadastro, ip);
    }

    public void verificarSolicitacao(String ip) {
        verificarOrigem(solicitacao, ip);
    }

    public void verificarRedefinicao(String ip) {
        verificarOrigem(redefinicao, ip);
    }

    public boolean permiteDestinatario(String emailNormalizado) {
        return destinatario.permite(emailNormalizado, clock.millis());
    }

    private void verificarOrigem(Limite limite, String ip) {
        if (!limite.permite(ip, clock.millis())) {
            throw new LimiteContaPublicaException();
        }
    }

    private record Janela(long inicio, int tentativas) {
    }

    private static final class Limite {

        private final LinkedHashMap<String, Janela> janelas = new LinkedHashMap<>();
        private final int maximo;
        private final long duracao;

        private Limite(int maximo, Duration duracao) {
            this.maximo = maximo;
            this.duracao = duracao.toMillis();
        }

        private synchronized boolean permite(String chave, long agora) {
            var primeira = janelas.firstEntry();
            while (primeira != null && agora - primeira.getValue().inicio() >= duracao) {
                janelas.pollFirstEntry();
                primeira = janelas.firstEntry();
            }
            var atual = janelas.get(chave);
            if (atual == null) {
                if (janelas.size() >= CAPACIDADE) {
                    return false;
                }
                janelas.put(chave, new Janela(agora, 1));
                return true;
            }
            if (atual.tentativas() >= maximo) {
                return false;
            }
            janelas.put(chave, new Janela(atual.inicio(), atual.tentativas() + 1));
            return true;
        }
    }
}
