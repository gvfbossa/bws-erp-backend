ALTER TABLE assinatura
    ADD COLUMN stripe_modo_live boolean,
    ADD COLUMN stripe_terminal boolean NOT NULL DEFAULT false,
    ADD COLUMN proxima_consulta_stripe timestamptz,
    ADD COLUMN revisao_stripe bigint NOT NULL DEFAULT 0;

CREATE INDEX ix_assinatura_consulta_stripe ON assinatura (proxima_consulta_stripe, empresa_id)
    WHERE proxima_consulta_stripe IS NOT NULL;

ALTER TABLE tentativa_checkout
    ADD COLUMN iniciada_em timestamptz,
    ADD COLUMN stripe_modo_live boolean,
    ADD COLUMN stripe_price_id varchar(255),
    ADD COLUMN reserva uuid,
    ADD COLUMN reserva_ate timestamptz,
    ADD COLUMN proxima_consulta timestamptz,
    ADD CONSTRAINT ck_checkout_reserva CHECK ((reserva IS NULL) = (reserva_ate IS NULL));

CREATE UNIQUE INDEX uk_checkout_subscription ON tentativa_checkout (stripe_subscription_id)
    WHERE stripe_subscription_id IS NOT NULL;
CREATE INDEX ix_checkout_consulta ON tentativa_checkout (proxima_consulta, id)
    WHERE estado IN ('ABERTA', 'INCERTA') AND proxima_consulta IS NOT NULL;

CREATE TABLE evento_stripe (
    stripe_modo_live boolean NOT NULL,
    evento_id varchar(255) NOT NULL,
    tipo varchar(100) NOT NULL,
    objeto_id varchar(255) NOT NULL,
    recebido_em timestamptz NOT NULL,
    proxima_tentativa timestamptz NOT NULL,
    tentativas integer NOT NULL DEFAULT 0,
    reserva uuid,
    concluido_em timestamptz,
    PRIMARY KEY (stripe_modo_live, evento_id)
);

CREATE INDEX ix_evento_stripe_pendente ON evento_stripe (stripe_modo_live, proxima_tentativa, evento_id)
    WHERE concluido_em IS NULL;
