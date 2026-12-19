-- rollback-v1.0.10.sql
-- Desfaz a v1.0.10 (schema comprovantes com a tabela de comprovantes em jsonb).
-- Não roda sozinho: é um script de volta, aplicado manualmente quando a v1.0.10 precisar ser revertida.
--
-- Passos, numa transação só:
--   1. derruba o schema comprovantes com CASCADE (leva a tabela, índices, FK, CHECKs e grants);
--   2. apaga de catalogo.chave_idempotencia as chaves da rota 'POST /comprovantes' (ver comentário abaixo);
--   3. restaura o COMMENT ON COLUMN em catalogo.modelo.versao ao texto original da v1.0.04
--      (metadado, não dado).
--
-- ATENÇÃO: DROP SCHEMA ... CASCADE apaga TODOS os comprovantes gravados. Rode apenas
-- conscientemente (parada de emissão + backup, se houver dados de verdade).
--
-- Uso (a partir de infra/local/postgres):
--   docker exec -i <container> psql -v ON_ERROR_STOP=1 -U <admin> -d <banco> < rollback/rollback-v1.0.10.sql

BEGIN;

DROP SCHEMA comprovantes CASCADE;

-- Sem este DELETE, a aplicação que repetisse um POST /comprovantes com a mesma Idempotency-Key
-- em até 24 h receberia o replay gravado (201 de um comprovante que não existe mais). Só a
-- rota 'POST /comprovantes' sai: as chaves das demais rotas (ex.: 'POST /campos') continuam.
DELETE FROM catalogo.chave_idempotencia WHERE rota = 'POST /comprovantes';

-- Texto original da v1.0.04 (cria-tabela-modelo). Histórico: a expressão "comprovantes do NoSQL"
-- foi superada pela v1.0.10 (design D1); aqui só se restaura o que a v1.0.04 dizia, caso a v1.0.10 seja revertida.
COMMENT ON COLUMN catalogo.modelo.versao IS
  'Versão de negócio (1-999). A chave (id_modelo, versao) é a referência gravada nos comprovantes do NoSQL e nunca muda depois de publicada.';

COMMIT;