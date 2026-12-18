ALTER TABLE usuario
    ADD COLUMN titular_contratacao boolean NOT NULL DEFAULT false,
    DROP CONSTRAINT ck_usuario_contato_cadastral,
    ADD CONSTRAINT ck_usuario_contato_cadastral CHECK (
        (cpf IS NULL OR cpf ~ '^[0-9]{11}$')
        AND (telefone IS NULL OR telefone ~ '^[1-9][0-9]{9,10}$')
        AND (cpf IS NULL OR telefone IS NOT NULL)
    ),
    ADD CONSTRAINT ck_usuario_titular_contratacao CHECK (
        NOT titular_contratacao OR (ativo AND cpf IS NOT NULL AND perfil <> 'SUPER_ADMIN')
    );

-- Na V6, CPF e endereço cadastral eram gravados juntos pelo cadastro público.
-- Contar inclusive candidatos inativos para evitar escolher entre possíveis responsáveis.
WITH candidatas AS (
    SELECT empresa_id
      FROM usuario
     WHERE cpf IS NOT NULL
     GROUP BY empresa_id
    HAVING count(*) = 1
)
UPDATE usuario u SET titular_contratacao = true
  FROM candidatas c JOIN empresa e ON e.id = c.empresa_id
 WHERE u.empresa_id = c.empresa_id AND u.cpf IS NOT NULL
   AND u.ativo AND u.perfil <> 'SUPER_ADMIN' AND e.cep IS NOT NULL
   AND e.id <> '00000000-0000-4000-8000-000000000001';

CREATE UNIQUE INDEX ux_usuario_titular_empresa ON usuario (empresa_id) WHERE titular_contratacao;

CREATE FUNCTION proteger_titular_contratacao() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        IF OLD.titular_contratacao THEN
            RAISE EXCEPTION USING ERRCODE = '23514', CONSTRAINT = 'ck_usuario_titular_contratacao',
                MESSAGE = 'Titular da contratação protegido';
        END IF;
        RETURN OLD;
    END IF;
    IF NEW.titular_contratacao IS DISTINCT FROM OLD.titular_contratacao OR
        (OLD.titular_contratacao AND
            (NEW.id, NEW.empresa_id) IS DISTINCT FROM (OLD.id, OLD.empresa_id)) THEN
        RAISE EXCEPTION USING ERRCODE = '23514', CONSTRAINT = 'ck_usuario_titular_contratacao',
            MESSAGE = 'Vínculo de titularidade imutável';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_proteger_titular_contratacao
    BEFORE UPDATE OR DELETE ON usuario
    FOR EACH ROW EXECUTE FUNCTION proteger_titular_contratacao();

CREATE TABLE auditoria_cadastral (
    id uuid PRIMARY KEY,
    empresa_id uuid NOT NULL,
    usuario_id uuid NOT NULL,
    operacao varchar(20) NOT NULL CHECK (operacao IN ('DADOS_PESSOAIS', 'TROCA_SENHA', 'ENDERECO', 'CONVERSAO_PJ')),
    momento timestamptz NOT NULL,
    FOREIGN KEY (empresa_id, usuario_id) REFERENCES usuario (empresa_id, id) ON DELETE RESTRICT
);
