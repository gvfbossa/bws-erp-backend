ALTER TABLE empresa
    ADD COLUMN ativacao_pendente boolean NOT NULL DEFAULT false,
    ADD CONSTRAINT ck_empresa_ativacao_pendente CHECK (NOT (ativo AND ativacao_pendente));

CREATE TABLE recuperacao_senha (
    id uuid PRIMARY KEY,
    empresa_id uuid NOT NULL,
    usuario_id uuid NOT NULL,
    digest varchar(64) NOT NULL,
    expira_em timestamptz NOT NULL,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    created_by uuid,
    updated_by uuid,
    CONSTRAINT uq_recuperacao_senha_usuario UNIQUE (empresa_id, usuario_id),
    CONSTRAINT uq_recuperacao_senha_digest UNIQUE (digest),
    CONSTRAINT ck_recuperacao_senha_digest CHECK (digest ~ '^[0-9a-f]{64}$'),
    CONSTRAINT fk_recuperacao_senha_usuario FOREIGN KEY (empresa_id, usuario_id)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_recuperacao_senha_created_by FOREIGN KEY (empresa_id, created_by)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT,
    CONSTRAINT fk_recuperacao_senha_updated_by FOREIGN KEY (empresa_id, updated_by)
        REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT
);
