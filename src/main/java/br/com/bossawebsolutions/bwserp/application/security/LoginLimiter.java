package br.com.bossawebsolutions.bwserp.application.security;

import br.com.bossawebsolutions.bwserp.application.exception.LimiteLoginException;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class LoginLimiter {

    private final Clock clock;

    private final Map<String, Janela> janelas = new HashMap<>();

    private record Janela(long inicio, int tentativas) {
    }

    public LoginLimiter(Clock clock) {
        this.clock = clock;
    }

    public synchronized void verificar(String ip) {
        long agora = clock.millis();
        janelas.entrySet().removeIf(e -> agora - e.getValue().inicio() >= 60000);
        var atual = janelas.get(ip);
        if ((atual != null && atual.tentativas() >= 10) || (atual == null && janelas.size() >= 10000)) {
            throw new LimiteLoginException();
        }
        janelas.put(ip, new Janela(atual == null ? agora : atual.inicio(), atual == null ? 1 : atual.tentativas() + 1));
    }
}
