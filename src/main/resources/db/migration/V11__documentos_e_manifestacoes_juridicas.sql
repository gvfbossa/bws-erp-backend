CREATE TABLE documento_juridico (
    id uuid PRIMARY KEY,
    tipo varchar(32) NOT NULL CHECK (tipo IN ('TERMOS_DE_USO', 'CONDICOES_DE_ASSINATURA', 'POLITICA_DE_PRIVACIDADE')),
    versao varchar(40) NOT NULL CHECK (btrim(versao) <> ''),
    estado varchar(16) NOT NULL CHECK (estado IN ('EM_PREPARACAO', 'APROVADO', 'SINTETICO')),
    conteudo text NOT NULL CHECK (btrim(conteudo) <> ''),
    hash_sha256 varchar(64) NOT NULL CHECK (hash_sha256 = encode(sha256(convert_to(conteudo, 'UTF8')), 'hex')),
    vigencia_em timestamptz NOT NULL,
    UNIQUE (tipo, versao),
    UNIQUE (tipo, estado, vigencia_em),
    UNIQUE (id, tipo, versao, hash_sha256)
);

ALTER TABLE assinatura ADD CONSTRAINT uq_assinatura_empresa_id UNIQUE (empresa_id, id);
ALTER TABLE tentativa_checkout ADD CONSTRAINT uq_checkout_assinatura_id UNIQUE (assinatura_id, id);

CREATE TABLE manifestacao_juridica (
    id uuid PRIMARY KEY,
    empresa_id uuid NOT NULL,
    usuario_id uuid NOT NULL,
    assinatura_id uuid NOT NULL,
    tentativa_id uuid,
    documento_id uuid NOT NULL,
    tipo_documento varchar(32) NOT NULL,
    versao varchar(40) NOT NULL,
    hash_sha256 varchar(64) NOT NULL,
    tipo varchar(24) NOT NULL,
    momento timestamptz NOT NULL,
    valor_centavos bigint,
    moeda varchar(3),
    periodicidade varchar(16),
    FOREIGN KEY (empresa_id, usuario_id) REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT,
    FOREIGN KEY (empresa_id, assinatura_id) REFERENCES assinatura (empresa_id, id) ON DELETE RESTRICT,
    FOREIGN KEY (assinatura_id, tentativa_id) REFERENCES tentativa_checkout (assinatura_id, id) ON DELETE RESTRICT,
    FOREIGN KEY (documento_id, tipo_documento, versao, hash_sha256)
        REFERENCES documento_juridico (id, tipo, versao, hash_sha256) ON DELETE RESTRICT,
    UNIQUE NULLS NOT DISTINCT (empresa_id, tentativa_id, tipo_documento),
    CHECK ((tipo_documento = 'POLITICA_DE_PRIVACIDADE' AND tipo = 'CIENCIA_PRIVACIDADE')
        OR (tipo_documento IN ('TERMOS_DE_USO', 'CONDICOES_DE_ASSINATURA') AND tipo = 'ACEITE_CONTRATUAL')),
    CHECK ((tentativa_id IS NULL OR tipo = 'CIENCIA_PRIVACIDADE')
            AND num_nonnulls(valor_centavos, moeda, periodicidade) = 0
        OR (tentativa_id IS NOT NULL AND tipo = 'ACEITE_CONTRATUAL'
            AND num_nonnulls(valor_centavos, moeda, periodicidade) = 3
            AND valor_centavos > 0 AND moeda ~ '^[A-Z]{3}$' AND btrim(periodicidade) <> ''))
);

CREATE INDEX ix_manifestacao_empresa_momento ON manifestacao_juridica (empresa_id, momento DESC, id);

CREATE FUNCTION impedir_alteracao_prova_juridica() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION USING ERRCODE = '23514', MESSAGE = 'Registro jurídico imutável';
END;
$$;

CREATE TRIGGER documento_juridico_imutavel BEFORE UPDATE OR DELETE ON documento_juridico
    FOR EACH ROW EXECUTE FUNCTION impedir_alteracao_prova_juridica();
CREATE TRIGGER manifestacao_juridica_imutavel BEFORE UPDATE OR DELETE ON manifestacao_juridica
    FOR EACH ROW EXECUTE FUNCTION impedir_alteracao_prova_juridica();
