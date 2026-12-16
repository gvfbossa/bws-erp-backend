ALTER TABLE tentativa_checkout
    ADD COLUMN modo_checkout varchar(16) NOT NULL DEFAULT 'HOSPEDADO',
    ADD CONSTRAINT ck_checkout_modo CHECK (modo_checkout IN ('HOSPEDADO', 'ELEMENTS'));

ALTER TABLE sessao
    ADD COLUMN digest_contratacao varchar(64),
    ADD CONSTRAINT uk_sessao_digest_contratacao UNIQUE (digest_contratacao),
    ADD CONSTRAINT ck_sessao_contratacao CHECK (
        digest_contratacao IS NULL OR (somente_cobranca AND digest_contratacao ~ '^[0-9a-f]{64}$')),
    DROP CONSTRAINT ck_sessao_prazos,
    ADD CONSTRAINT ck_sessao_prazos CHECK (
        expira_em = created_at + CASE
            WHEN digest_contratacao IS NOT NULL THEN interval '30 minutes'
            WHEN somente_cobranca THEN interval '5 minutes'
            ELSE interval '24 hours' END
        AND ultima_atividade >= created_at AND ultima_atividade < expira_em
        AND (revogada_em IS NULL OR revogada_em >= created_at));
