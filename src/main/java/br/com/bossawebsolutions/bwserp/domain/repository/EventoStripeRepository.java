package br.com.bossawebsolutions.bwserp.domain.repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class EventoStripeRepository {

    private final JdbcClient jdbc;

    public EventoStripeRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void registrar(boolean live, String id, String tipo, String objeto, Instant agora) {
        jdbc.sql("""
                insert into evento_stripe (stripe_modo_live, evento_id, tipo, objeto_id, recebido_em, proxima_tentativa)
                values (:live, :id, :tipo, :objeto, :agora, :agora) on conflict do nothing
                """).param("live", live).param("id", id).param("tipo", tipo).param("objeto", objeto)
                .param("agora", utc(agora)).update();
    }

    public Optional<Trabalho> reservar(boolean live, Instant agora, Instant ate) {
        UUID reserva = UUID.randomUUID();
        return jdbc.sql("""
                with disponivel as (
                    select evento_id from evento_stripe where stripe_modo_live = :live
                        and concluido_em is null and proxima_tentativa <= :agora
                    order by proxima_tentativa, evento_id limit 1 for update skip locked
                )
                update evento_stripe e set proxima_tentativa = :ate, reserva = :reserva, tentativas = tentativas + 1
                from disponivel d where e.stripe_modo_live = :live and e.evento_id = d.evento_id
                returning e.evento_id, e.tipo, e.objeto_id, e.tentativas
                """).param("live", live).param("agora", utc(agora)).param("ate", utc(ate)).param("reserva", reserva)
                .query((rs, row) -> new Trabalho(rs.getString("evento_id"), rs.getString("tipo"),
                        rs.getString("objeto_id"), rs.getInt("tentativas"), reserva)).optional();
    }

    public void concluir(boolean live, Trabalho trabalho, Instant agora) {
        jdbc.sql("""
                update evento_stripe set concluido_em = :agora, reserva = null
                where stripe_modo_live = :live and evento_id = :id and reserva = :reserva
                """).param("live", live).param("id", trabalho.id()).param("reserva", trabalho.reserva())
                .param("agora", utc(agora)).update();
    }

    public void reagendar(boolean live, Trabalho trabalho, Instant depois) {
        jdbc.sql("""
                update evento_stripe set proxima_tentativa = :depois, reserva = null
                where stripe_modo_live = :live and evento_id = :id and reserva = :reserva
                """).param("live", live).param("id", trabalho.id()).param("reserva", trabalho.reserva())
                .param("depois", utc(depois)).update();
    }

    private static OffsetDateTime utc(Instant momento) {
        return momento.atOffset(ZoneOffset.UTC);
    }

    public record Trabalho(String id, String tipo, String objeto, int tentativas, UUID reserva) {
    }
}
