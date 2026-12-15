-- Famílias de sessão independentes de contexto empresarial. Sem dados iniciais.
CREATE TABLE sessao (
    id uuid PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    created_by uuid REFERENCES usuario(id) ON DELETE RESTRICT,
    updated_by uuid REFERENCES usuario(id) ON DELETE RESTRICT,
    usuario_id uuid NOT NULL REFERENCES usuario(id) ON DELETE RESTRICT,
    expira_em timestamp(6) with time zone NOT NULL,
    ultima_atividade timestamp(6) with time zone NOT NULL,
    revogada_em timestamp(6) with time zone,
    geracao bigint NOT NULL,
    CONSTRAINT ck_sessao_prazos CHECK (
        expira_em = created_at + interval '24 hours'
        AND ultima_atividade >= created_at AND ultima_atividade < expira_em
        AND (revogada_em IS NULL OR revogada_em >= created_at)),
    CONSTRAINT ck_sessao_geracao CHECK (geracao >= 0)
);
CREATE INDEX ix_sessao_usuario ON sessao(usuario_id);
CREATE INDEX ix_sessao_expiracao ON sessao(expira_em);

-- Histórico consumido é preservado para detectar reutilização, sem token bruto.
CREATE TABLE refresh_token (
    id uuid PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    created_by uuid REFERENCES usuario(id) ON DELETE RESTRICT,
    updated_by uuid REFERENCES usuario(id) ON DELETE RESTRICT,
    sessao_id uuid NOT NULL REFERENCES sessao(id) ON DELETE RESTRICT,
    digest varchar(64) NOT NULL,
    geracao bigint NOT NULL,
    consumido_em timestamp(6) with time zone,
    CONSTRAINT uk_refresh_digest UNIQUE (digest),
    CONSTRAINT uk_refresh_geracao UNIQUE (sessao_id, geracao),
    CONSTRAINT ck_refresh_digest CHECK (digest ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_refresh_geracao CHECK (geracao >= 0),
    CONSTRAINT ck_refresh_consumo CHECK (consumido_em IS NULL OR consumido_em >= created_at)
);
