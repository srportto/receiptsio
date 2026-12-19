## Why

A change `emissao-consulta-comprovantes` está com 21/21 tarefas marcadas, 648 testes verdes e auditoria APROVADA, mas uma exploração em 2026-12-19, com as duas APIs rodando contra um PostgreSQL descartável, mostrou que ela não cumpre a própria spec. Um único `POST /comprovantes` aceito derruba `GET /comprovantes`, e o comprovante é imutável, então a API não tem como desfazer o dano. É preciso corrigir agora, enquanto só existe um comprovante no banco local: depois de gravado, um dado inválido não pode mais ser corrigido.

### O que foi comprovado

| # | Gravidade | Entrada | Resultado observado | Esperado |
|---|---|---|---|---|
| 1 | Crítico | `numero_lote: 9223372036854775808` (INTEIRO acima de 64 bits) | POST 201; depois `GET /comprovantes` responde **500** em toda página que contenha a linha | 400 na emissão; listagem nunca cai por causa de uma linha |
| 2 | Crítico | `valor: "abc"`, `""` ou `"1,5"`; `data_hora_transacao: "ontem"` ou sem fuso; `id_transacao: "nao-uuid"` | **201**, gravado para sempre | 400: a spec exige recusar valor incompatível com o `tipoDado` |
| 3 | Crítico | Modelo publicado com dois campos de mesmo nome e tipos diferentes (o catálogo permite) | Um campo apaga o outro em silêncio: `{"codigo": 42}` grava `indexadores: {}` e nenhum filtro encontra o comprovante | Modelo ambíguo não publica nem emite |
| 4 | Importante | Campo TEXTO obrigatório com `""` ou `"  "` | **201** | 400: `aceitaNuloVazio = false` recusa nulo **e vazio** |
| 5 | Importante | `\u0000` em um valor, ou `?indexador2=%00` | **500** nas duas APIs | 400 |
| 6 | Importante | Surrogate solto (`"a\ud800b"`) | 201, com o valor trocado por `a?b` sem aviso | 400 |
| 7 | Importante | Qualquer erro do banco na emissão | O log traz um trecho de `valores` (no teste, `cpf_pagador`) | Valor de comprovante nunca aparece em log |
| 8 | Importante | `npm run verificar:api` no portal | Falha (saída 1): os dois contratos mudaram e os tipos não foram regerados | Saída 0 |
| 9 | Menor | `?indexador2=a&indexador2=b` | 200 vazio: vira o texto `a,b` | 400 (entrada estrita) |
| 10 | Menor | Filtro com UTF-8 inválido (`%ED%A0%80`) | 500 | 400 |
| 11 | Menor | `verificar-catalogo.sql` depois de conceder `UPDATE`/`DELETE` à escrita | Os cenários "escrita tenta UPDATE/DELETE" continuam OK: o 42501 vem da falta de `SELECT` para o `WHERE`. `UPDATE` só em uma coluna passa por todos | O cenário falha quando o privilégio existe |

**Por que os testes não pegaram:** eles só exercitam o tipo JSON errado (texto onde se espera número), nunca o tipo JSON certo com conteúdo inválido. E nenhum teste da query lê valores nos extremos que a command aceita gravar.

## What Changes

- **Validação de conteúdo por `tipoDado` na emissão** (itens 1, 2, 4, 5 e 6): `DECIMAL`, `DATA`, `DATA_HORA` e `UUID` passam a ter o formato conferido, `INTEIRO` passa a ter faixa, campo obrigatório recusa vazio e em branco, e texto que o banco não consegue guardar com fidelidade é recusado. O contrato já prometia esses formatos, então não há quebra de contrato; corpos inválidos antes aceitos passam a responder 400.
- **Leitura tolerante na consulta** (item 1): qualquer linha já gravada é listada; nenhum valor de uma linha derruba a página.
- **Nomes de campo ambíguos** (item 3): a publicação recusa com 422 o modelo cuja composição tem dois campos diferentes com o mesmo nome; a emissão recusa com 409 um modelo já `ATIVO` nessa situação.
- **Filtros estritos** (itens 5, 9 e 10): `indexadorN` com NUL, parâmetro repetido e codificação inválida respondem 400.
- **Dados do comprovante fora dos logs** (item 7): as duas APIs deixam de registrar o detalhe do erro do servidor PostgreSQL.
- **Contratos e tipos do portal** (item 8): `openapi.yaml` das duas APIs atualizados e tipos do portal regerados, sem tela nova. Corrige também dois textos errados: o de que o detalhe do comprovante pertence à query (a rota não existe, então o `Location` hoje responde 404) e o exemplo da mensagem de `size`.
- **Verificador e rollback do banco** (item 11): cenários de privilégio que falham de verdade, inclusive para privilégio por coluna. O rollback da v1.0.10 passa a apagar as chaves de idempotência de `POST /comprovantes`; sem isso, um replay em até 24 h devolveria 201 para um comprovante apagado.
- **Registro corrigido na change original**: o design D4 afirma que `INSERT ... RETURNING` não exige `SELECT`, o que é falso (o código já contorna), e o D2 afirma que chavear por nome é seguro sem tratar o item 3.

**Fora de escopo:** `GET /comprovantes/{id}`, canonicalização dos indexadores (`"10.5"` ≠ `"10.50"`, UUID em maiúsculas ≠ minúsculas), filtro por modelo, telas no portal, autenticação, remoção de comprovantes inválidos já gravados e migration nova.

## Capabilities

### New Capabilities

Nenhuma.

### Modified Capabilities

- `emissao-comprovantes`: formato por `tipoDado`, vazio em obrigatório, texto não armazenável, modelo com nomes ambíguos, dados fora do log.
- `consulta-comprovantes`: filtros estritos (NUL, repetido, codificação inválida) e listagem que tolera qualquer linha gravada.
- `edicao-catalogo-modelos`: a publicação ganha a pré-condição de nomes de campo sem ambiguidade.
- `postgres-local`: verificação efetiva dos privilégios do schema `comprovantes` e rollback sem replay órfão.

As duas primeiras ainda não existem em `openspec/specs/`: **`emissao-consulta-comprovantes` precisa ser arquivada antes desta change**.

## Impact

- `apps/gestao-comprovantescommand`: `ComposicaoModelo`, regra de formato por tipo no domínio, `EmitirComprovanteService`, `PublicarModeloService`/`Modelo`, uma exceção de conflito, `ApiExceptionHandler` e a URL do datasource.
- `apps/gestao-comprovantesquery`: `Validacao`, `ComprovantesController`, `ComprovantesJdbc`, `ApiExceptionHandler` e a URL do datasource.
- `docs/contratos-rest/*`: os dois `openapi.yaml`, READMEs e coleções Bruno.
- `apps/gestao-comprovantesweb`: só `src/api/gerado/*.ts`. A tela de publicação já mostra a mensagem de violações que não conhece.
- `infra/local/postgres`: `verificar-catalogo.sql`, `rollback-v1.0.10.sql` e um comentário na v1.0.10. Nenhuma mudança de esquema, role ou `.env`.
