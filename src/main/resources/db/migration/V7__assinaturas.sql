CREATE TABLE assinatura (
    id uuid PRIMARY KEY,
    empresa_id uuid NOT NULL UNIQUE REFERENCES empresa (id) ON DELETE RESTRICT,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    created_by uuid,
    updated_by uuid,
    version bigint NOT NULL DEFAULT 0,
    geracao_acesso bigint NOT NULL DEFAULT 0,
    modalidade varchar(16) NOT NULL,
    situacao varchar(24) NOT NULL,
    pago_ate timestamptz,
    carencia_ate timestamptz,
    gratuidade_inicio timestamptz,
    gratuidade_fim timestamptz,
    cancelamento_agendado_em timestamptz,
    encerrada_em timestamptz,
    ultima_fatura_valida varchar(255),
    stripe_customer_id varchar(255) UNIQUE,
    stripe_subscription_id varchar(255) UNIQUE,
    stripe_price_id varchar(255),
    CONSTRAINT ck_assinatura_modalidade CHECK (modalidade IN ('COMERCIAL', 'VIP', 'INTERNA')),
    CONSTRAINT ck_assinatura_situacao CHECK (
        situacao IN ('PENDENTE_PAGAMENTO', 'ATIVA', 'INADIMPLENTE', 'CANCELADA', 'SEM_COBERTURA')
    ),
    CONSTRAINT ck_assinatura_vigencia CHECK (
        (modalidade = 'VIP' AND gratuidade_inicio IS NOT NULL
            AND (gratuidade_fim IS NULL OR gratuidade_fim > gratuidade_inicio))
        OR (modalidade <> 'VIP' AND gratuidade_inicio IS NULL AND gratuidade_fim IS NULL)
    ),
    CONSTRAINT ck_assinatura_carencia CHECK (
        (carencia_ate IS NULL AND (modalidade <> 'COMERCIAL' OR situacao <> 'INADIMPLENTE'
            OR cancelamento_agendado_em IS NOT NULL OR encerrada_em IS NOT NULL OR pago_ate IS NULL))
        OR (carencia_ate IS NOT NULL AND modalidade = 'COMERCIAL' AND situacao = 'INADIMPLENTE'
            AND cancelamento_agendado_em IS NULL AND encerrada_em IS NULL AND pago_ate IS NOT NULL
            AND carencia_ate = pago_ate + interval '72 hours')
    ),
    CONSTRAINT ck_assinatura_interna CHECK (
        (modalidade = 'INTERNA') = (empresa_id = '00000000-0000-4000-8000-000000000001')
        AND (modalidade <> 'INTERNA' OR situacao = 'ATIVA')
    )
);

INSERT INTO assinatura (id, empresa_id, created_at, updated_at, modalidade, situacao)
SELECT gen_random_uuid(), id, current_timestamp, current_timestamp,
    CASE WHEN id = '00000000-0000-4000-8000-000000000001' THEN 'INTERNA' ELSE 'COMERCIAL' END,
    CASE WHEN id = '00000000-0000-4000-8000-000000000001' THEN 'ATIVA' ELSE 'PENDENTE_PAGAMENTO' END
FROM empresa;

-- O registro de intenção é a fronteira para uma futura criação de Checkout.
-- ABERTA e INCERTA bloqueiam concessões VIP mesmo depois da expiração prevista.
CREATE TABLE tentativa_checkout (
    id uuid PRIMARY KEY,
    assinatura_id uuid NOT NULL REFERENCES assinatura (id) ON DELETE RESTRICT,
    chave_idempotencia varchar(255) NOT NULL UNIQUE,
    stripe_session_id varchar(255) UNIQUE,
    stripe_subscription_id varchar(255),
    expira_em timestamptz,
    estado varchar(16) NOT NULL CHECK (estado IN ('ABERTA', 'INCERTA', 'ENCERRADA'))
);

CREATE INDEX ix_checkout_assinatura ON tentativa_checkout (assinatura_id);
CREATE UNIQUE INDEX uk_checkout_em_andamento ON tentativa_checkout (assinatura_id)
    WHERE estado IN ('ABERTA', 'INCERTA');
CREATE INDEX ix_assinatura_vip_expiracao ON assinatura (gratuidade_fim, id)
    WHERE modalidade = 'VIP' AND situacao = 'ATIVA' AND gratuidade_fim IS NOT NULL;

ALTER TABLE sessao
    ADD COLUMN somente_cobranca boolean NOT NULL DEFAULT false,
    ADD COLUMN geracao_acesso bigint NOT NULL DEFAULT 0,
    DROP CONSTRAINT ck_sessao_prazos,
    ADD CONSTRAINT ck_sessao_prazos CHECK (
        expira_em = created_at + CASE WHEN somente_cobranca THEN interval '5 minutes' ELSE interval '24 hours' END
        AND ultima_atividade >= created_at AND ultima_atividade < expira_em
        AND (revogada_em IS NULL OR revogada_em >= created_at)
    );
