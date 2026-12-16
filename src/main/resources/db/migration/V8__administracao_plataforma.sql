CREATE TABLE email_reservado_plataforma (
    email varchar(254) PRIMARY KEY,
    usuario_id uuid NOT NULL CHECK (usuario_id IN (
        '00000000-0000-4000-8000-000000000011', '00000000-0000-4000-8000-000000000012'
    ))
);

INSERT INTO email_reservado_plataforma (email, usuario_id) VALUES
    ('gvfbossa@hotmail.com', '00000000-0000-4000-8000-000000000011'),
    ('alyne.osbourne@gmail.com', '00000000-0000-4000-8000-000000000012');

ALTER TABLE usuario
    DROP CONSTRAINT ck_usuario_perfil,
    ADD CONSTRAINT ck_usuario_perfil CHECK (perfil IN ('ADMIN', 'VENDEDOR', 'SUPER_ADMIN')),
    ADD CONSTRAINT ck_usuario_permanente CHECK (
        perfil <> 'SUPER_ADMIN' OR (id IN (
            '00000000-0000-4000-8000-000000000011', '00000000-0000-4000-8000-000000000012'
        ) AND ativo AND empresa_id = '00000000-0000-4000-8000-000000000001')
    );

CREATE FUNCTION proteger_usuario_plataforma() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP <> 'INSERT' THEN
        IF OLD.perfil = 'SUPER_ADMIN' THEN
            IF TG_OP = 'DELETE' THEN
                RAISE EXCEPTION USING ERRCODE = '23514', CONSTRAINT = 'ck_usuario_permanente',
                    MESSAGE = 'Identidade de plataforma protegida';
            END IF;
            IF (NEW.id, NEW.empresa_id, NEW.email, NEW.perfil, NEW.ativo)
                    IS DISTINCT FROM (OLD.id, OLD.empresa_id, OLD.email, OLD.perfil, OLD.ativo) THEN
                RAISE EXCEPTION USING ERRCODE = '23514', CONSTRAINT = 'ck_usuario_permanente',
                    MESSAGE = 'Identidade de plataforma protegida';
            END IF;
        END IF;
        IF TG_OP = 'DELETE' THEN
            RETURN OLD;
        END IF;
        IF (NEW.id, NEW.email, NEW.perfil) IS NOT DISTINCT FROM (OLD.id, OLD.email, OLD.perfil) THEN
            RETURN NEW;
        END IF;
    END IF;
    IF EXISTS (
        SELECT 1 FROM email_reservado_plataforma r WHERE r.email = NEW.email
            AND (r.usuario_id <> NEW.id OR NEW.perfil <> 'SUPER_ADMIN')
    ) OR (NEW.perfil = 'SUPER_ADMIN' AND NOT EXISTS (
        SELECT 1 FROM email_reservado_plataforma r WHERE r.email = NEW.email AND r.usuario_id = NEW.id
    )) THEN
        RAISE EXCEPTION USING ERRCODE = '23514', CONSTRAINT = 'ck_usuario_email_reservado',
            MESSAGE = 'Identidade de plataforma protegida';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_proteger_usuario_plataforma
    BEFORE INSERT OR UPDATE OR DELETE ON usuario
    FOR EACH ROW EXECUTE FUNCTION proteger_usuario_plataforma();

CREATE TABLE auditoria_administrativa (
    id uuid PRIMARY KEY,
    empresa_id uuid NOT NULL REFERENCES empresa (id) ON DELETE RESTRICT,
    ator_id uuid REFERENCES usuario (id) ON DELETE RESTRICT,
    operacao varchar(16) NOT NULL CHECK (operacao IN ('CONCEDER_VIP', 'REVOGAR_VIP', 'EXPIRAR_VIP')),
    motivo varchar(240) NOT NULL,
    momento timestamptz NOT NULL,
    resultado varchar(16) NOT NULL CHECK (resultado = 'APLICADA'),
    modalidade_anterior varchar(16) NOT NULL,
    situacao_anterior varchar(24) NOT NULL,
    inicio_anterior timestamptz,
    fim_anterior timestamptz,
    modalidade_atual varchar(16) NOT NULL,
    situacao_atual varchar(24) NOT NULL,
    inicio_atual timestamptz,
    fim_atual timestamptz,
    chave_idempotencia varchar(100),
    UNIQUE (empresa_id, chave_idempotencia),
    CHECK ((operacao = 'EXPIRAR_VIP' AND ator_id IS NULL AND chave_idempotencia IS NULL)
        OR (operacao <> 'EXPIRAR_VIP' AND ator_id IS NOT NULL AND chave_idempotencia IS NOT NULL))
);
CREATE INDEX ix_auditoria_empresa_momento ON auditoria_administrativa (empresa_id, momento DESC);
