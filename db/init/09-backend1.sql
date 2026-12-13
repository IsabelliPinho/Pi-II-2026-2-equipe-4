-- PostgreSQL 16. Rodar após 08-unicidade-cadastros.sql.
-- A carga opcional de db/seed é independente desta migração.
BEGIN;
SET LOCAL search_path TO public, extensions, pg_temp;

-- O primeiro número permanece em cliente.telefone, inclusive para cadastros antigos.
CREATE TABLE IF NOT EXISTS cliente_telefone (
    cliente_id integer NOT NULL REFERENCES cliente(id) ON UPDATE CASCADE ON DELETE CASCADE,
    ordem integer NOT NULL CHECK (ordem >= 0),
    telefone varchar(20) NOT NULL CHECK (telefone ~ '^\(\d{2}\) \d{4,5}-\d{4}$'),
    PRIMARY KEY (cliente_id, ordem),
    UNIQUE (cliente_id, telefone)
);
-- Em ambientes que expõem public via PostgREST, só o serviço com acesso ao banco lê os contatos.
ALTER TABLE cliente_telefone ENABLE ROW LEVEL SECURITY;

-- Mesma expressão da busca por dígitos em ClienteRepository. pg_trgm vem do script 03.
CREATE INDEX IF NOT EXISTS idx_cliente_fone_digitos ON cliente USING gin
    (replace(replace(replace(telefone, '(', ''), ') ', ''), '-', '') gin_trgm_ops);
CREATE INDEX IF NOT EXISTS idx_adicional_fone_digitos ON cliente_telefone USING gin
    (replace(replace(replace(telefone, '(', ''), ') ', ''), '-', '') gin_trgm_ops);

CREATE OR REPLACE FUNCTION checar_telefone_cliente()
RETURNS trigger LANGUAGE plpgsql SET search_path = public, pg_temp AS $$
DECLARE
    repetido boolean;
BEGIN
    IF TG_TABLE_NAME = 'cliente' THEN
        SELECT EXISTS (SELECT 1 FROM cliente_telefone
                       WHERE cliente_id = NEW.id AND telefone = NEW.telefone) INTO repetido;
    ELSE
        SELECT telefone = NEW.telefone INTO repetido
        FROM cliente WHERE id = NEW.cliente_id FOR UPDATE;
    END IF;
    IF repetido THEN
        RAISE EXCEPTION 'O telefone principal já consta entre os adicionais.'
            USING ERRCODE = '23505', CONSTRAINT = 'uq_telefone_principal_adicional';
    END IF;
    RETURN NEW;
END $$;

CREATE OR REPLACE TRIGGER conferir_adicional
BEFORE INSERT OR UPDATE OF cliente_id, telefone ON cliente_telefone
FOR EACH ROW EXECUTE FUNCTION checar_telefone_cliente();
CREATE OR REPLACE TRIGGER conferir_principal
BEFORE UPDATE OF telefone ON cliente
FOR EACH ROW EXECUTE FUNCTION checar_telefone_cliente();

ALTER TABLE item_pedido
    ADD COLUMN IF NOT EXISTS andar varchar(40),
    ADD COLUMN IF NOT EXISTS cobertura varchar(100),
    ADD COLUMN IF NOT EXISTS decoracao varchar(1000),
    ADD COLUMN IF NOT EXISTS restricoes varchar(1000);

-- Preserva os sete estados da migração 07 e os dados históricos.
ALTER TABLE pedido DROP CONSTRAINT IF EXISTS ck_pedido_status;
ALTER TABLE pedido ADD CONSTRAINT ck_pedido_status CHECK (status_pedido IN
    ('PENDENTE','CONFIRMADO','EM_PRODUCAO','PRONTO','ENTREGUE','ATENDIDO','CANCELADO'));

-- A configuração continua opcional. Uma URL inválida interrompe a transação.
ALTER TABLE configuracao_loja DROP CONSTRAINT IF EXISTS ck_loja_planilha;
ALTER TABLE configuracao_loja ADD CONSTRAINT ck_loja_planilha CHECK (
    url_planilha_financeira IS NULL OR (
        url_planilha_financeira ~* '^https://[a-z0-9][a-z0-9.-]*(:[0-9]+)?([/?#][^[:space:]]*)?$'
        AND url_planilha_financeira NOT ILIKE '%/EXEMPLO-ID/%'
    )
);

-- O perfil é gravado depois do usuario pelo JPA. Completar o vínculo na mesma transação.
-- Nunca reutilizar uma identidade por semelhança de nomes.
LOCK TABLE usuario, usuario_perfil, gerente IN SHARE ROW EXCLUSIVE MODE;

CREATE OR REPLACE FUNCTION vincular_gerente(conta_id integer)
RETURNS void LANGUAGE plpgsql SET search_path = public, pg_temp AS $$
DECLARE
    conta usuario%ROWTYPE;
    responsavel integer;
BEGIN
    SELECT * INTO conta FROM usuario WHERE id = conta_id FOR UPDATE;
    IF NOT FOUND OR conta.gerente_id IS NOT NULL OR NOT EXISTS (
        SELECT 1 FROM usuario_perfil up JOIN perfil p ON p.id = up.perfil_id
        WHERE up.usuario_id = conta_id AND p.nome = 'GERENTE'
    ) THEN
        RETURN;
    END IF;

    -- Compatibilidade com a coluna BCrypt obrigatória da tabela legada.
    INSERT INTO gerente(nome, senha) VALUES (btrim(conta.nome), conta.senha_hash)
    RETURNING id INTO responsavel;
    UPDATE usuario SET gerente_id = responsavel WHERE id = conta_id;
EXCEPTION WHEN unique_violation THEN
    RAISE EXCEPTION 'Conflito de gerente na conta %. Confira o vínculo e os homônimos.', conta_id
        USING ERRCODE = '23505', CONSTRAINT = 'uq_gerente_nome_normalizado';
END $$;

CREATE OR REPLACE FUNCTION vincular_gerente_apos_perfil()
RETURNS trigger LANGUAGE plpgsql SET search_path = public, pg_temp AS $$
BEGIN
    PERFORM vincular_gerente(NEW.usuario_id);
    RETURN NEW;
END $$;

CREATE OR REPLACE TRIGGER completar_gerente
AFTER INSERT OR UPDATE OF usuario_id, perfil_id ON usuario_perfil
FOR EACH ROW EXECUTE FUNCTION vincular_gerente_apos_perfil();

DO $$
DECLARE
    conta_id integer;
BEGIN
    FOR conta_id IN
        SELECT u.id FROM usuario u
        JOIN usuario_perfil up ON up.usuario_id = u.id
        JOIN perfil p ON p.id = up.perfil_id
        WHERE p.nome = 'GERENTE' AND u.gerente_id IS NULL
        ORDER BY u.id
    LOOP
        PERFORM vincular_gerente(conta_id);
    END LOOP;
END $$;

COMMIT;
