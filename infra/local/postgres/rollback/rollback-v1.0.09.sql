-- rollback-v1.0.09.sql
-- Desfaz a v1.0.09 (várias versões ATIVO por id_modelo e UPDATE (situacao) para catalogo_escrita).
-- Não roda sozinho: é um script de volta, aplicado manualmente quando a v1.0.09 precisar ser revertida.
--
-- Passos, numa transação só:
--   1. confere se algum id_modelo tem mais de uma versão ATIVO; se tiver, aborta com RAISE EXCEPTION
--      listando os conflitos (nada é alterado). Para prosseguir, o operador deve inativar as versões
--      excedentes (ATIVO -> INATIVO) antes de rodar de novo;
--   2. recria uk_modelo_ativo exatamente como na v1.0.04 (no máximo uma ATIVO por id_modelo);
--   3. revoga o UPDATE (situacao) dos templates da catalogo_escrita (concedido pela v1.0.09).
--
-- Uso (a partir de infra/local/postgres):
--   docker exec -i <container> psql -v ON_ERROR_STOP=1 -U <admin> -d <banco> < rollback/rollback-v1.0.09.sql

BEGIN;

DO $$
DECLARE
  conflitos TEXT;
BEGIN
  SELECT string_agg(c.id_modelo || ' (' || c.total || ' versões ATIVO)', ', ' ORDER BY c.id_modelo)
    INTO conflitos
    FROM (SELECT id_modelo, count(*) AS total
            FROM catalogo.modelo
           WHERE situacao = 'ATIVO'
           GROUP BY id_modelo
          HAVING count(*) > 1) c;
  IF conflitos IS NOT NULL THEN
    RAISE EXCEPTION 'rollback v1.0.09 abortado: id_modelo com mais de uma versão ATIVO: %', conflitos;
  END IF;
END $$;

-- Igual à v1.0.04 (cria-tabela-modelo)
CREATE UNIQUE INDEX uk_modelo_ativo ON catalogo.modelo (id_modelo) WHERE situacao = 'ATIVO';

REVOKE UPDATE (situacao) ON catalogo.template_estrutural, catalogo.template_variavel FROM catalogo_escrita;

COMMIT;
