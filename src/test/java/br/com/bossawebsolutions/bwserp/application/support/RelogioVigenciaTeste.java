package br.com.bossawebsolutions.bwserp.application.support;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

public final class RelogioVigenciaTeste extends Clock {

    private final AtomicReference<Instant> agora;
    private final ZoneId zona;

    public RelogioVigenciaTeste(Instant inicio) {
        this(new AtomicReference<>(inicio), ZoneOffset.UTC);
    }

    private RelogioVigenciaTeste(AtomicReference<Instant> agora, ZoneId zona) {
        this.agora = agora;
        this.zona = zona;
    }

    public void avancarPara(Instant instante) {
        agora.updateAndGet(anterior -> {
            if (instante.isBefore(anterior)) {
                throw new IllegalArgumentException("O relógio da rodada só pode avançar.");
            }
            return instante;
        });
    }

    @Override
    public ZoneId getZone() {
        return zona;
    }

    @Override
    public Clock withZone(ZoneId zona) {
        return new RelogioVigenciaTeste(agora, zona);
    }

    @Override
    public Instant instant() {
        return agora.get();
    }
}
