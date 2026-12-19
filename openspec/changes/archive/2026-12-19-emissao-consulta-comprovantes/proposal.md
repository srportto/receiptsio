## Why

O receiptsio gerencia o catálogo de modelos de comprovante, mas não há como emitir nem consultar um comprovante de verdade — a plataforma é um fim em si mesma. O catálogo foi desenhado para a emissão: a situação `ATIVO` significa "disponível para emissão de comprovante", o template estrutural tem indexadores (posições 1–5, "chaves de busca") e o comentário do schema diz que `(id_modelo, versao)` é "a referência gravada nos comprovantes". Esta primeira fatia fecha o ciclo catálogo → emissão → consulta e valida as decisões do catálogo contra um uso real.

## What Changes

- **Emissão** (`POST /comprovantes` na `gestao-comprovantescommand`): cria um comprovante a partir de um modelo `ATIVO`, validando os `valores` contra a composição do modelo (campo pertence aos templates, compatibilidade com `tipoDado`, campos obrigatórios presentes, indexadores não vazios). `Idempotency-Key` obrigatória, reaproveitando o mecanismo de `chave_idempotencia` (replay grava status, `Location` e corpo).
- **Consulta** (`GET /comprovantes` na `gestao-comprovantesquery`): listagem paginada por offset (`{items, pagination}`, mesmo padrão de `GET /modelos`) com filtros opcionais por indexador `indexador1`–`indexador5`, combináveis por E lógico.
- **Nova persistência**: schema `comprovantes` no PostgreSQL existente — tabela `comprovante` com `valores` (JSONB, chaveado por `nomeCampo`) e `indexadores` (JSONB chaveado pela posição 1–5, desnormaisado no momento da emissão), FK composta para `catalogo.modelo` e índice GIN em `indexadores`. A decisão de usar JSONB no lugar do NoSQL do design original fica registrada em `design.md` (D1), com gatilho de revisão.
- **Migration v1.0.10** + concessões às roles existentes: `catalogo_escrita` ganha INSERT no schema `comprovantes` (sem UPDATE/DELETE — imutabilidade garantida também no banco); `catalogo_leitura` ganha SELECT. Nenhuma variável nova no `.env`.
- **Contratos como fonte da verdade**: atualização dos `openapi.yaml` e das coleções Bruno das duas apps; erros seguem RFC 9457 (`application/problem+json`).
- **Fora de escopo**: telas no portal, detalhe de comprovante por id, desativação/exclusão de comprovante, autenticação/autorização, migração física para NoSQL.

## Capabilities

### New Capabilities

- `emissao-comprovantes`: emissão de comprovantes pela API de escrita — validação no catálogo (modelo ATIVO, composição, tipos, obrigatoriedade, indexadores), idempotência por `Idempotency-Key` e persistência no schema `comprovantes`.
- `consulta-comprovantes`: consulta dos comprovantes emitidos pela API de leitura — listagem com filtros por indexador e paginação por offset, seguindo as convenções de `consulta-catalogo-modelos`.

### Modified Capabilities

Nenhuma. A emissão apenas lê o catálogo (nenhum requisito de `catalogo-modelos-comprovante`, `edicao-catalogo-modelos` ou `consulta-catalogo-modelos` muda); a migration nova cumpre os requisitos existentes de `postgres-local` (ordem, segredos, nomes); o portal não é tocado.

## Impact

- `apps/gestao-comprovantescommand`: novo caso de uso de emissão (validação lê o catálogo na mesma conexão/role), porta de persistência de comprovante, adaptador JDBC (INSERT + registro de idempotência na mesma transação) e controller.
- `apps/gestao-comprovantesquery`: novo controller/caso de uso/adaptador JDBC para a listagem de comprovantes (sem join com o catálogo: os indexadores já vêm desnormalizados na emissão).
- `infra/local/postgres`: migration `v1.0.10` (schema, tabela, FK, índices, concessões), verificação do schema `comprovantes` e rollback.
- `docs/contratos-rest/gestao-comprovantescommand` e `docs/contratos-rest/gestao-comprovantesquery`: `openapi.yaml` + coleções Bruno.
- `docs/documenta-catalogo`: atualização da arquitetura/ecossistema para incluir o fluxo de emissão (ajuste).
- **Não afetados**: `gestao-comprovantesweb` (portal), `.env.example`, Docker Compose, seeds existentes.