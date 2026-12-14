-- A unidade é definida no catálogo. Preços de vendas antigas não podem ser inferidos.
BEGIN;
SET LOCAL lock_timeout = '10s';

ALTER TABLE produto ADD COLUMN IF NOT EXISTS unidade varchar(5);
UPDATE produto SET unidade = CASE
    WHEN lower(btrim(nome)) ~ '^(bolo|torta|naked cake)( |$)' THEN 'KG'
    WHEN lower(btrim(nome)) ~ '^cento( |$)' THEN 'CENTO'
    ELSE 'UN'
END WHERE unidade IS NULL;
-- Cargas antigas que informam apenas nome e preço continuam aceitas como unidades.
ALTER TABLE produto ALTER COLUMN unidade SET DEFAULT 'UN';
ALTER TABLE produto ALTER COLUMN unidade SET NOT NULL;
ALTER TABLE produto DROP CONSTRAINT IF EXISTS ck_produto_unidade;
ALTER TABLE produto ADD CONSTRAINT ck_produto_unidade CHECK (unidade IN ('KG', 'UN', 'CENTO'));

-- Novos itens guardam o valor integral da linha, antes do desconto do pedido.
ALTER TABLE item_pedido ADD COLUMN IF NOT EXISTS valor_item numeric(23,2)
    CHECK (valor_item >= 0);
COMMIT;
