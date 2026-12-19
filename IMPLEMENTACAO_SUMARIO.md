# Sumário de Implementação: Catálogo de Modelos de Comprovante (PostgreSQL local)

**Repositório:** receiptsio · **Banco:** PostgreSQL 18 em Docker (`infra/local/postgres`)
**Estado:** ✅ catálogo implementado, corrigido e comprovado; API de consulta `gestao-comprovantesquery` (2026-11-22, auditada e arquivada em 2026-11-28); API de escrita `gestao-comprovantescommand` e migration `v1.0.08` (2026-11-28); clone, publicação e várias versões ativas com migration `v1.0.09` (2026-12-13); emissão e consulta de comprovantes em JSONB com migration `v1.0.10` (2026-12-19); correção da emissão e da consulta na change `corrigir-emissao-consulta-comprovantes` (seção 7.5, 2026-12-19)

Duas changes OpenSpec construíram o catálogo. A segunda existe porque a primeira foi arquivada com todas as tarefas marcadas, mas um banco que **não subia** (validação real em 2026-11-22).

| Change | Data | O que fez |
|---|---|---|
| `criar-banco-catalogo-modelos-comprovante` | 2026-10-09 | criou o schema, triggers, roles, seed e o primeiro verificador |
| `corrigir-catalogo-modelos-comprovante` | 2026-11-22 | corrigiu a subida, fechou as brechas de imutabilidade, reescreveu a prova e alinhou ao `docs/` |

A explicação do modelo e a aderência ao `docs/` estão em `infra/local/postgres/explicacao.md`; os comandos em `infra/local/postgres/README.md`.

---

## 1. Estado atual do catálogo

- **Schema `catalogo`:** `campo`, `template_estrutural`, `template_estrutural_campo`, `template_variavel`, `template_variavel_campo`, `modelo` e a view `vw_modelo_completo` (fonte de carga do cache).
- **11 migrations** (`v1.0.00` … `v1.0.10`), aplicadas pelo entrypoint do Docker na primeira subida.
- **Schema `comprovantes` (`v1.0.10`):** tabela `comprovante` (JSONB `valores` e `indexadores`, id `uuidv7()` por padrão),
  fora do schema `catalogo`, para emissão e consulta de comprovantes a partir de modelos `ATIVO`.
- **Várias versões `ATIVO` por `idModelo` (`v1.0.09`):** o índice `uk_modelo_ativo` foi removido e `catalogo_escrita` ganhou `UPDATE (situacao)` nos templates (para a publicação marcá-los `PUBLICADO`).
- **Situação do template (`v1.0.08`):** `RASCUNHO` | `PUBLICADO`, com backfill a partir dos modelos publicados; modelo `RASCUNHO` pode não ter templates (`ck_modelo_publicado_com_templates`); unicidade de `ordem` e `posicao_indexador` verificada no commit (`DEFERRABLE INITIALLY DEFERRED`); view com `LEFT JOIN`; tabela `chave_idempotencia`.
- **Lock otimista:** coluna `data_version` (não `version`) em `campo`, `template_estrutural`, `template_variavel` e `modelo`.
- **Sem trigger de auditoria:** o banco só preenche `data_hora_criacao`/`data_hora_atualizacao` no INSERT (`DEFAULT now()`); a aplicação renova `data_hora_atualizacao` e `data_version` a cada UPDATE. `data_hora_criacao` é protegida por privilégio de coluna.
- **Triggers só de regra de negócio** (versão publicada = `ATIVO`/`INATIVO`):
  - transições `RASCUNHO → ATIVO`, `ATIVO ↔ INATIVO` (publicado não volta a rascunho; `RASCUNHO → INATIVO` é rejeitado);
  - publicação exige indexador na posição 1, inclusive em `INSERT` já publicado;
  - modelo publicado é imutável (chave, descrição, templates), assim como seus templates e associações;
  - campo em uso por modelo publicado não muda de `nome_campo`/`tipo_dado`;
  - locks de linha serializam publicar × editar (sem *write skew*).
- **Roles:** `catalogo_leitura` (SELECT) e `catalogo_escrita` (SELECT/INSERT/DELETE + UPDATE por coluna, sem `data_hora_criacao`, sem DDL).
- **Seed de inspeção:** `COMPPIX` v1 `INATIVO`/v2 `ATIVO`/v3 `RASCUNHO`, `COMPTED` (5 indexadores), `COMPBOL` v1 `ATIVO` e v2 `RASCUNHO` sem indexador 1; 29 campos.
- **Nomes isolados:** container `postgres18-receiptsio`, volume `receiptsio_pg_data`, rede `receiptsio_postgres`; nome do banco e do usuário vêm do `.env` (nada fixo nas migrations).

---

## 2. Change 1 — `criar-banco-catalogo-modelos-comprovante` (2026-10-09)

Cinco grupos, 18 tarefas: limpeza da infra legada e isolamento de nomes; verificador e primeira migration; schema do catálogo; roles, seed e consultas; prova final e documentação.

> **Atenção:** o que esta change declarou como pronto **não estava**. A validação de 2026-11-22 mostrou que `v1.0.01` e `v1.0.06` falhavam, que `verificar-catalogo.sql` abortava (e, mesmo corrigido, saía com 0 com cenários falhando) e que havia brechas de imutabilidade. Tudo foi tratado na change 2.

---

## 3. Change 2 — `corrigir-catalogo-modelos-comprovante` (2026-11-22)

22 tarefas, todas concluídas, cada uma com prova (comando executado e saída lida).

### Achados e correções

| # | Achado | Correção |
|---|---|---|
| B1 | `UNIQUE (LOWER(...))` em `CREATE TABLE` é erro de sintaxe: o banco não subia | regra fica no índice único `uk_campo_nome_tipo` |
| B2 | `run_sql` descartava `-v senha_...`: roles não eram criadas | repassa os argumentos ao `psql` |
| I1 | `INSERT` direto como `ATIVO` pulava o indexador 1 | trigger também no INSERT |
| I2 | campo de modelo publicado podia mudar de nome/tipo | trigger `fn_campo_imutavel` |
| I3 | chave `(id_modelo, versao)` de modelo publicado podia mudar | congelada no trigger do modelo |
| I4 | corrida entre publicar e editar o template (*write skew*) | `FOR UPDATE`/`FOR SHARE` dentro dos triggers |
| I5 | `data_hora_criacao` podia mudar | privilégio de coluna, sem trigger |
| C1 | consulta de cache com produto cartesiano (32/32 em vez de 8/4) | view `vw_modelo_completo` com subconsultas por template |
| A1 | faltavam `descricao`, `descricao_campo_template` e datas nas associações | implementados |
| N1 | `\q 1` não existe no psql: o verificador nunca falharia de verdade | falha vira erro SQL com `ON_ERROR_STOP` (saída 3) |
| N2 | `SET search_path = 'catalogo, public'` criava um schema chamado `"catalogo, public"` | `catalogo, public` via `format('%s')` |
| N3 | `RASCUNHO → INATIVO` congelava a versão sem validar o indexador 1 | rejeitado |
| N4 | `ON DELETE RESTRICT` levanta `23001`, não `23503` | verificação espera `23001` |

### Decisões do dono do produto
- `version` → `data_version`, para não confundir com a `versao` de negócio.
- Nenhum trigger de auditoria; os triggers de imutabilidade continuam no banco.
- Templates com `nome_template` obrigatório e `descricao` opcional.
- Associações com `descricao_campo_template` opcional e datas, sem `data_version`.

### Provas (2026-11-22)
- Subida limpa por `docker compose`: `healthy`, 0 `ERROR`, 8 migrations.
- `verificar-catalogo.sql`: **75/75 OK**, saída 0, nada residual.
- `verificar-concorrencia.sh`: OK nos dois sentidos (a sessão que espera durou ~3,2 s).
- **RED** sobre as migrations antigas: 23 cenários FALHA (saída 3) e concorrência FALHA nos dois sentidos (saída 1).
- **Provas negativas:** remover uma CHECK faz só o cenário correspondente falhar; remover os locks faz a concorrência falhar.
- Banco com outro nome/usuário sobe sem erro; `timezone` e `search_path` corretos.

---

## 4. Arquivos

### `infra/local/postgres/`
- `migrations/v1.0.00` … `v1.0.09` — extensões/schema/timezone; `campo`; templates estrutural e variável; `modelo` + view; triggers; roles; seed; situação do template, rascunho sem partes, constraints deferidas e idempotência; várias versões ativas e publicação.
- `verificar-catalogo.sql` — 98 cenários, SQLSTATE exato, falha com saída 3.
- `verificar-concorrencia.sh` — publicar × editar com duas sessões reais.
- `exemplos-queries.sql` — consultas e regras em ação, numa transação revertida.
- `README.md`, `info_pra_run_v18.txt`, `explicacao.md` — documentação.
- `postgres-db-v18.yml`, `dockerfile` — ambiente.

### Raiz e OpenSpec
- `.env.example` — variáveis obrigatórias (`DB_NAME`, `DB_USER_NAME`, `DB_PASSWORD`, `DB_PORT`, senhas das duas roles).
- `openspec/specs/catalogo-modelos-comprovante` e `openspec/specs/postgres-local` — specs vigentes.
- `openspec/changes/archive/` — as duas changes.

---

## 5. Notas

1. Sem código Java: o portão do `java-revisor` não se aplica.
2. Prova = comando executado com saída e código de saída lidos; nunca `-DskipTests`.
3. O volume legado `postgres_pg_data` do projeto de origem não é tocado.
4. A infra só roda as migrations com volume vazio: editar uma migration exige `down -v` + `up`. Quando existir ambiente com dados ou aplicação, passam a valer migrations incrementais (Flyway/Liquibase).

## 6. Aplicação de consulta: `gestao-comprovantesquery` (change `gestao-comprovantesquery`)

API REST **somente leitura** do catálogo, para a tela web de administração (`apps/gestao-comprovantesquery`).
Java 25 + Spring Boot 4, hexagonal, `JdbcClient` com SQL explícito. Detalhes e comandos em
`apps/gestao-comprovantesquery/README.md`.

- **Rotas:** `GET /modelos` (filtros opcionais `situacao`, `idModelo`, `versao`; paginação por offset com o objeto `Pagination`,
  `size` máx. 100) e `GET /modelos/{idModelo}/versoes/{versao}` (modelo + campos estruturais e variáveis). Sem `situacao`, lista tudo.
- **Contrato fora do código:** `docs/contratos-rest/gestao-comprovantesquery/` (`openapi.yaml` + coleção Bruno). A aplicação não tem
  anotações OpenAPI; cada resposta dos testes é validada contra os schemas do `openapi.yaml`.
- **Somente leitura em duas camadas:** role `catalogo_leitura` (só `SELECT`, `42501` em escrita) e sessão `read-only`
  (`readOnlyMode=always`). Sem rota de escrita (405).
- **Sem segurança embutida:** sem Spring Security, autenticação ou CORS (camada web/gateway).
- **Limites:** pool de 10 conexões (espera 2 s), `query-timeout` de 5 s, `size` ≤ 100; falhas viram 503 com `Retry-After`;
  erros em RFC 9457 sem vazamento de SQL, tabela ou pilha.
- **Achados da implementação:** (1) o binder do Boot deixa `${VARIAVEL}` ausente como texto: `VerificaConfiguracaoBanco` passou a
  falhar na subida nomeando a variável; (2) com `autocommit`, o pgjdbc só aplica `read-only` dentro de transação: `readOnlyMode=always`;
  (3) o Postgres checa privilégio antes de `read-only`, então a role e a sessão são provadas separadamente; (4) o Boot omite
  `type` (`about:blank`) em Problem Details: o contrato passou a seguir a RFC 9457 (`type` opcional); (5) a porta 8080 cai em
  faixa reservada do Windows nesta máquina: padrão `9080` (`SERVER_PORT`).
- **Provas (2026-11-22):** `mvn clean verify` com 106 testes verdes (Testcontainers sobre a imagem real do catálogo, migrations e seed);
  prova negativa do contrato (alterar o `openapi.yaml` derruba 9 testes de API); aplicação real contra o banco do compose lida
  pela rede com a senha da role; coleção Bruno 8/8 por runner local equivalente (o CLI do Bruno não foi executado: a instalação via
  `npx` foi negada pelo ambiente; rode `bru run modelos --env local` na pasta `bruno`).
- **Auditoria (2026-11-28):** `java-revisor` APROVADO após corrigir os achados (jsonb com obrigatório ausente, queda e retorno do banco
  com pool aquecido, causa raiz no log, senha errada como 500, prazo total por leitura, validação alinhada ao contrato). Change arquivada.
- **Ajuste da change `gestao-comprovantescommand` (BREAKING):** `templateEstrutural`/`templateVariavel` aceitam `null` (rascunho sem
  partes) e trazem `situacao`. `mvn clean verify`: 137 testes verdes.
- **Não incluído:** pipeline da aplicação.

### 6.1 Listagens de campos e templates (change `gestao-comprovantesquery-listagens`, 2026-12-13)

Cinco rotas GET somadas à query, para a tela de administração listar e detalhar campos e templates. Contrato em
`docs/contratos-rest/gestao-comprovantesquery/openapi.yaml`; coleção Bruno com as pastas `campos/` e `templates/`.

- **Rotas:** `GET /campos` (filtros `nome` e `tipoDado`, paginação); `GET /templates-estruturais` e `GET /templates-variaveis`
  (filtros `situacao` RASCUNHO|PUBLICADO e `nome`, paginação, item com `quantidadeCampos`); `GET /templates-estruturais/{idTemplate}`
  e `GET /templates-variaveis/{idTemplate}` (campos em `ordem`, `modelosQueUsam`). 404 se o id não existir ou for de outro tipo.
- **Decisões:**
  - ordem fixa `lower(nome) COLLATE "C"` com desempate pelo id, para o resultado não depender do locale do banco;
  - filtro `nome` com `%` e `_` tratados como literais (escapados), e `nome` vazio é 400 (não é "sem filtro");
  - `quantidadeCampos` por subconsulta correlacionada, para o template sem campos sair com 0;
  - `modelosQueUsam` com teto de 200 itens e `modelosQueUsamTruncado` indicando o corte;
  - sem `ETag` nas rotas de consulta: a edição com `If-Match` é da `gestao-comprovantescommand`;
  - `LeituraCatalogo` compartilhado entre as rotas novas e as de `modelos`, com a mesma role `catalogo_leitura` e as mesmas
    proteções (pool, `query-timeout`, 503 com `Retry-After`).
- **Provas:** suíte da aplicação com 222 testes verdes (222/222), incluindo a validação de cada resposta contra o `openapi.yaml`.
- **Ponta a ponta (2026-12-13):** `curl` contra a aplicação de pé (porta 9080) e o banco do compose, com os status conferidos
  (saída em `C:\Users\Caiqu\AppData\Local\Temp\claude\acd3dba5fc84f60d\8d1b7c7c-a873-4bab-b06a-6b08b89112b4\scratchpad\e2e-query-listagens.txt`).
  O CLI do Bruno não foi executado (o `npx` é bloqueado no ambiente).

## 7. Aplicação de escrita: `gestao-comprovantescommand` e migration `v1.0.08` (change `gestao-comprovantescommand`)

API REST de **escrita** do catálogo para montar modelos em rascunho (`apps/gestao-comprovantescommand`, porta 9081). Java 25 + Spring
Boot 4, hexagonal, Spring Data JPA (Hibernate 7), role `catalogo_escrita`. Detalhes e comandos em `apps/gestao-comprovantescommand/README.md`;
contrato em `docs/contratos-rest/gestao-comprovantescommand/` (`openapi.yaml` + coleção Bruno).

- **Rotas:** criar campo; criar e alterar modelo `RASCUNHO` (merge patch, `null` desvincula a parte); criar template estrutural e
  variável; renomear template estrutural `RASCUNHO`; substituir a lista de campos de um template (`PUT …/campos`, atômico); GETs
  com `ETag`. Nenhuma rota altera `situacao` (publicação é a próxima feature).
- **Banco (`v1.0.08`):** situação do template com backfill (triggers de template desligados só durante o backfill, na mesma
  transação); FKs de template anuláveis em rascunho; unicidade de ordem/indexador deferida para o commit; view com `LEFT JOIN` e
  situação dos templates; `chave_idempotencia` (a role de leitura não a enxerga). Nenhum trigger novo.
- **Concorrência:** `If-Match` obrigatório (428 sem ele, 412 desatualizado), `@Version` em `data_version`; substituir associações
  sobe a versão do template exatamente 1 (o `OPTIMISTIC_FORCE_INCREMENT` previsto incrementava duas vezes ou devolvia `ETag`
  atrasado — ver D2 do design).
- **Idempotência:** `Idempotency-Key` em todo `POST`; replay devolve status, `Location`, `ETag` e corpo originais; corpo diferente → 422;
  requisições simultâneas se serializam pela PK. Expurgo de hora em hora (> 24 h, lotes de 1000).
- **Limites e falhas:** pool 5 (espera 2 s), `statement_timeout` 5 s, `lock_timeout` 2 s, corpo 64 KB, lista de 200 itens; lock retido,
  pool esgotado, banco fora, deadlock e serialização → 503 com `Retry-After`; credencial recusada → 500; RFC 9457 sem vazamento.
- **Achados da implementação:** (1) o Jackson 3 convertia número em texto mesmo com coerção escalar desligada: coerção textual
  explícita; (2) com o banco caindo no meio da escrita, o rollback falho escondia a causa e a resposta era 500: a tradução usa a
  falha original (503); (3) a ponta a ponta mostrou que propriedade desconhecida escondia os demais erros do 400: todos vêm juntos agora.
- **Provas (2026-11-28):** `verificar-catalogo.sql` 98/98 e `verificar-concorrencia.sh` com saída 0 sobre volume novo;
  `mvn clean verify` da command com 228 testes verdes (Testcontainers, role real, contrato conferido centralmente em toda resposta,
  provas negativas de contrato e camelCase, concorrência e limites com tempos medidos: lock 503 em ~2 s, pool esgotado em ~0,5 s,
  banco parado → 503 e volta sem reiniciar); query com 137 testes verdes; ponta a ponta com volume novo, query e command de pé:
  30/30 requisições das duas coleções por runner equivalente (o CLI do Bruno não está instalado e o `npx` é bloqueado; rode
  `bru run --env local` nas pastas `bruno`), terminando com a query detalhando o modelo criado pela command.
- **Auditoria (2026-11-28):** `java-revisor` APROVADO na segunda rodada. A primeira apontou que dois `PUT …/campos` concorrentes
  incluindo o mesmo campo davam 409 em vez de 412: a raiz do template passou a ser travada (`PESSIMISTIC_WRITE` com checagem de
  versão) antes do diff, provado por teste determinístico com duas transações.
- **Decisão registrada (2026-11-28) — `situacao` no INSERT de template:** a role `catalogo_escrita` tem `INSERT` na tabela inteira
  e o banco aceitaria um template já `PUBLICADO`. Por decisão do dono do produto, **a role não muda**: a regra é tratada na
  aplicação (o corpo de criação não aceita `situacao` e o template nasce sempre `RASCUNHO`). Toda aplicação nova que escrever no
  catálogo, inclusive a futura publicação, deve manter essa garantia no próprio código.
- **Pendência registrada:** `type` dos Problem Details é `about:blank` (os 409 se distinguem pelo `title`).

### 7.1 Clone, publicação e várias versões ativas (change `gestao-comprovantescommand-publicacao-clone`, 2026-12-13)

Fecha o ciclo de vida de um modelo: clonar uma versão para começar a próxima, editar o rascunho e publicar. Contrato
`docs/contratos-rest/gestao-comprovantescommand/openapi.yaml` 2.0.0.

- **Rotas novas:** `POST /modelos/{idModelo}/versoes/{versao}/clones` (corpo opcional `{descricao}`, `Idempotency-Key`, 201 + `Location`
  + `ETag`); `POST /modelos/{idModelo}/versoes/{versao}/publicacao` (sem corpo, `If-Match` e `Idempotency-Key`, 200 com `ETag`);
  `PATCH /templates-variaveis/{idTemplate}` (merge patch com `If-Match`, por simetria com o estrutural).
- **BREAKING `POST /modelos`:** `versao` saiu do corpo (propriedade desconhecida = 400). Um `idModelo` novo nasce na versão 1; um
  `idModelo` existente responde 409 com `detail` que indica o clone.
- **Decisões do dono do produto:** clonar **copia** os dois templates (ids novos, `RASCUNHO`, mesmas associações); os campos não são
  copiados (catálogo global); a origem pode estar em qualquer situação. Publicar **não** inativa as outras versões. A versão é
  calculada pelo backend (máximo + 1, serializada por `idModelo`); passar de 999 = 422.
- **Publicação:** numa transação, trava modelo e templates, valida as pré-condições (422 com todas em `errors[]`), marca os templates
  `RASCUNHO` como `PUBLICADO` e só então leva o modelo a `ATIVO`.
- **Banco (`v1.0.09`):** índice `uk_modelo_ativo` removido; `UPDATE (situacao)` concedido à `catalogo_escrita` nos templates.
- **Testes:** command com 41 suítes e 279 testes verdes. O teste de contrato (`ContratoOpenApi`) passou a falhar em rota fora do
  contrato; ficam de fora só as rotas operacionais (`/actuator/**`, `/disponibilidade`) e as rotas de eco definidas nos testes.
- **Provas (2026-12-13):** `mvn verify` da command com 279 testes e 0 falhas, erros ou ignorados; `mvn verify` da query com 235 testes
  e 0 falhas, erros ou ignorados. Ponta a ponta com banco descartável (migrations até a `v1.0.09`), command na 9081 e query na 9080:
  clone de COMPPIX v2 → v4 (201), replay do clone (201 igual), renomeação do template variável (200), edição da descrição (200),
  publicação (200 ATIVO), replay da publicação com a mesma chave (200 igual), 409 do `POST /modelos` de COMPPIX, 412 com ETag velho,
  e a query com COMPPIX v2 e v4 ambas `ATIVO`. O CLI do Bruno não foi executado (o `npx` é bloqueado no ambiente): o mesmo fluxo foi
  rodado por `curl`, com a saída em `C:\Users\Caiqu\AppData\Local\Temp\claude\acd3dba5fc84f60d\8d1b7c7c-a873-4bab-b06a-6b08b89112b4\scratchpad\e2e-curl.log`.

### 7.2 Portal web de gestão (change `gestao-comprovantesweb`, 2026-12-13)

Portal protótipo de uso local em `apps/gestao-comprovantesweb` (Vite + React + TypeScript estrito, Mantine, TanStack Query, Zod,
openapi-fetch). Detalhes, comandos e ordem de subida em `apps/gestao-comprovantesweb/README.md`.

- **O que entrega:** lista de modelos com filtros e página na URL; detalhe com templates, campos, descrição efetiva e checklist de
  publicação; telas de campos e de templates; novo modelo; editor do rascunho (descrição, criar e vincular template, renomear, lista
  de campos com indexadores); clone e publicação; tratamento de 412, 404, 409, 422 e 503 com a mesma chave de intenção.
- **Como fala com as APIs:** só pelo proxy do servidor de desenvolvimento (`/api/query` → 9080, `/api/command` → 9081). Sem CORS nas
  APIs. Chave `Idempotency-Key` por intenção, `If-Match` com o último `ETag`, erros RFC 9457 convertidos em `ErroApi`.
- **Testes:** 90 testes em 13 arquivos, todos verdes (Vitest, Testing Library, MSW). `typecheck` e `lint` sem erros; a verificação
  dos tipos gerados (`verificar:api`) confirma que `src/api/gerado` está em dia com os dois contratos.
- **Ponta a ponta (banco descartável, até a `v1.0.09`, as três aplicações de pé, `curl` pelo proxy do portal):** seed com
  `COMPPIX` v2, `COMPTED` v1 e `COMPBOL` v1 ativos; clone de `COMPPIX` v2 → v4 (201); descrição alterada, templates renomeados,
  `canal_pagamento` adicionado no fim da lista do variável e v4 publicada, com v2 e v4 `ATIVO` na query; publicação de `COMPBOL` v2
  recusada com 422 em `templateEstrutural.posicaoIndexador`; duas abas com o mesmo `ETag` (200 e 412). Com a command parada, o
  `POST` de modelo e de template devolveu 502 do proxy (não o 503 da API), tratado pelo portal como erro inesperado; após a volta,
  a mesma chave gerou 201 e o replay 201 igual, com um único modelo `COMPWEB` e um único template no banco.
- **Pendência resolvida:** o 502 do proxy com a command parada agora cai em "Serviço indisponível" com "Tentar novamente"
  (`src/api/problema.ts` trata 502 e 504 sem Problem Details como `indisponivel`). O passo 5 foi repetido no banco descartável:
  502 com a command parada; após a volta, 201 e replay 201 com a mesma chave, um único `COMPWEB` e um único template.

### 7.3 Associação de templates (change `portal-associar-templates`)

Permite escolher, copiar ou criar o template estrutural e o variável ao criar ou clonar um modelo, e trocá-los no editor.

- **Command:** `POST` de template aceita `idTemplateOrigem` (cópia das associações, em `RASCUNHO`, na mesma transação). O clone de
  modelo aceita `idTemplateEstrutural` e `idTemplateVariavel` opcionais: ausente copia da origem, informado é referenciado sem cópia,
  `null` é 400.
- **Query:** cada item da listagem de templates traz `quantidadeModelosQueUsam` e `possuiIndexador1`.
- **Portal:** seletor de template em Novo modelo, Clonar e editor do rascunho, com coluna Uso na lista de templates. Descrição das
  telas em `apps/gestao-comprovantesweb/README.md`.
- **Banco:** sem migration.

Estado: implementada, revisada e arquivada em 2026-12-14. Testes: command 313, query 244 e portal 177, sem falhas nem pulados.
Auditoria do `java-revisor` e revisão do portal: APROVADO (a do portal na 2ª passada).

**Prova ponta a ponta do portal (2026-12-14):** Chrome headless, com cliques e digitação reais, contra o portal, a query e a command
de pé e o banco recém-criado: 23 de 23 conferências, sem erro no console. O SQL confirmou que o clone com variável informado cria um
único template e que a troca A → B → A não altera os campos de B.

**Teste instável conhecido:** `PublicacaoModeloApiTest` (`publicarComLockDoTemplateRetido` e `publicarComLockDeLinhaRetido`) falhou
duas vezes por receber o 503 cerca de 0,4 s antes dos 1900 ms exigidos. Nesta máquina, o relógio do Docker Desktop salta cerca de 1 s
para a frente a cada 31 s, o que é a causa provável: o PostgreSQL recalcula o prazo do `lock_timeout` pelo relógio. O 503 e o estado do
banco estão certos; só o tempo medido varia.

**Prova ponta a ponta da API (2026-12-14):** banco descartável `receiptsio-e2e` (PostgreSQL 18, migrations até a `v1.0.09`, seed),
command e query de pé. A coleção Bruno da command foi executada por um executor equivalente (o CLI do Bruno não está instalado e não
pode ser instalado): 36 de 36 requisições com o status esperado e testes verdes, incluindo as novas de cópia de template, clone com
template informado, clone com template inexistente (422) e com `null` (400). O SQL confirmou: o clone de `COMPPIX` v2 informando
`Variáveis TED v1` criou um único template novo (o estrutural copiado, com as 9 associações da v2), nenhum template variável e
referenciou o informado; a cópia de `Estrutura TED v1` criou um estrutural `RASCUNHO` com as 11 associações, e a origem continuou
`PUBLICADO`, com o mesmo `ETag` e os mesmos campos.

**Divergência encontrada e corrigida:** `descricao: null` no clone respondia 201 (herdava a descrição da origem), mas o
contrato não aceita `null`. Agora responde 400 apontando `descricao`, sem criar nada. Sem a propriedade, ou sem corpo, o clone
continua herdando a descrição da origem.

### 7.4 Emissão e consulta de comprovantes (change `emissao-consulta-comprovantes`, 2026-12-19)

Primeira fatia de uso dos modelos: emitir um comprovante a partir de um modelo `ATIVO` e listar os emitidos por
indexadores. Sem banco NoSQL novo: **JSONB no próprio PostgreSQL**, em schema dedicado (decisão do dono do produto,
2026-12-19). Só APIs (sem telas no portal).

- **Rotas:** `POST /comprovantes` na command (corpo `{idModelo, versao, valores}`, `Idempotency-Key`, 201 + `Location` +
  `ComprovanteEmitido`; 404 modelo inexistente, 409 modelo não `ATIVO`, 422 mesma chave com corpo diferente) e
  `GET /comprovantes` na query (filtros opcionais `indexador1`–`indexador5` por igualdade estrita de texto, `page`/`size`
  padrão 20 máx. 100; itens autossuficientes com `valores` e `indexadores`; ordem fixa `data_hora_emissao` DESC com
  desempate `id_comprovante` DESC em índice btree).
- **Banco (`v1.0.10.-schema-comprovantes.sql`, aditiva):** schema `comprovantes`, tabela `comprovante` com `valores`
  e `indexadores` em JSONB; `indexadores` desnormalizados no momento da emissão com a posição como chave (`"1"`…`"5"`),
  índice GIN `jsonb_path_ops` para a contenção `@>` dos filtros; id com padrão `uuidv7()`. Sem `UPDATE`/`DELETE`:
  escrita só por `INSERT` (role `catalogo_escrita`) e leitura por `SELECT` (role `catalogo_leitura`); nenhuma credencial nova.
- **Forma dos valores na comunicação** (resolvido 2026-12-19): TEXTO/DECIMAL/UUID/DATA como string (DECIMAL como texto
  exato, DATA como `aaaa-mm-dd`, UUID como RFC 4122), DATA_HORA como ISO 8601 com offset, INTEIRO e BOOLEANO como JSON
  number/boolean. Limite único de corpo: 64 KB (decisão do dono do produto).
- **Regras de negócio na aplicação, banco como rede** (D6): composição do modelo (campo pertence ao template,
  obrigatórios presentes, tipo de dado válido) validada na command na mesma transação do `INSERT`; o banco só impõe o que
  consegue (PK, idempotência, grants). A query não revalida nada: só lê o que foi gravado.
- **Idempotência reaproveita `chave_idempotencia`** (D5): replay com a mesma chave e o mesmo corpo devolve o
  `ComprovanteEmitido` original (byte a byte); corpo diferente → 422.
- **Achados da implementação:** (1) a role de escrita não tem `SELECT` na tabela e o PostgreSQL 18 recusaria
  `INSERT ... RETURNING` (42501): o adaptador lê `uuidv7()` (identificador) e `now()` (instante) do banco ANTES do
  INSERT, na mesma transação — `now()` é estável dentro dela, então o lido é exatamente o que o
  `data_hora_emissao DEFAULT now()` persiste; quem decide o instante continua sendo o banco;
  (2) credencial recusada (SQLSTATE 28P01) é 500 genérico **sem** `Retry-After`, enquanto banco parado/esgotado é
  503 **com** `Retry-After` — a distinção é pela classe 28 na cadeia de causas, mesmo quando a falha original vem
  embrulhada em `CannotCreateTransactionException`; (3) o pool de teste de `ComprovantesApiTest` ficou limitado a
  2 conexões para caber no `max_connections` do container.
- **Provas (2026-12-19):** `mvn test` da command com 352 testes e da query com 296 testes, todos verdes (0 falhas,
  erros ou ignorados). Ponta a ponta com banco, command (9081) e query (9080) de pé: emissão do COMPTED v1 do seed
  (201 + `Location`, `indexadores` nas posições "1"–"5"), replay da mesma chave (201 byte a byte igual), filtro
  `indexador1` na query devolvendo exatamente o comprovante emitido, campo fora da composição + obrigatório ausente
  (400 com as duas ocorrências em `errors[]`), modelo inexistente (404), modelo não `ATIVO` (409), `size` inválido e
  parâmetro desconhecido na query (400); `SELECT count(*) FROM comprovantes.comprovante` = 1. O CLI do Bruno não foi
  executado (`npx` bloqueado no ambiente): o mesmo fluxo rodou por `curl`, com a saída registrada, e as coleções Bruno
  novas (`4-emissao-comprovantes/` na command, `comprovantes/` na query) foram escritas para `bru run`.
- **Auditoria (2026-12-19):** `java-revisor` (modo auditoria) APROVADO na primeira rodada, sem achados críticos nem importantes.
  Um Menor documental (o exemplo de `size` no contrato da query difere da mensagem em runtime) ficou como débito e foi
  corrigido na seção 7.5. Os seis riscos acumulados do briefing foram todos aceitos como está, com evidência (idempotência com replay byte a byte, pre-read de `uuidv7()`/`now()` na mesma transação, 404
  genérico padrão, pool de teste documentado, `versao` validada e acumulada, controller artificial só de teste).

### 7.5 Correções da emissão e da consulta (change `corrigir-emissao-consulta-comprovantes`, 2026-12-19)

**O que estava errado.** A change 7.4 tinha 21/21 tarefas, 648 testes verdes e auditoria aprovada. Uma exploração,
com as duas APIs contra um PostgreSQL descartável, mostrou que ela não cumpria a própria spec:

- INTEIRO acima de 64 bits (`numero_lote: 9223372036854775808`) era gravado (201), e `GET /comprovantes` passava a
  responder 500 em toda página com a linha. O comprovante é imutável: não havia como desfazer.
- Valor fora do formato do `tipoDado` (`"abc"`, `""`, `"1,5"`, data sem fuso, UUID inválido) era gravado (201).
- Modelo publicado com dois campos de mesmo nome e tipos diferentes: um campo apagava o outro em silêncio, e o
  comprovante não aparecia em nenhum filtro.
- Campo obrigatório TEXTO com `""` ou só com espaços era aceito.
- U+0000 respondia 500 na emissão e na consulta por indexador; na emissão, surrogate sem par virava `?` sem aviso.
- Erro de banco na emissão registrava trecho de `valores` (dado de comprovante) no log.
- `?indexador2=a&indexador2=b` devolvia 200 vazio, porque os valores eram juntados com vírgula.
- Codificação inválida na query string devolvia 500.
- `npm run verificar:api` do portal falhava: os contratos tinham mudado e os tipos não foram regerados.
- O verificador de privilégios aceitava `UPDATE`/`DELETE` concedidos, porque o cenário falhava por outra razão
  (falta de `SELECT` para o `WHERE`).

**Por que 648 testes verdes e a auditoria não pegaram.** Os testes enviavam só o tipo JSON errado (texto onde se
espera número), nunca o tipo certo com conteúdo inválido. Nenhum teste da consulta lia valores nos extremos que a
emissão aceitava. A auditoria aprovou o que os testes cobriam, e não havia entrada de borda contra o banco real.

**O que muda em cada parte (conforme o design e os contratos).**

- *Command (`gestao-comprovantescommand`):* regra de formato por `tipoDado` no domínio, com `switch` exaustivo;
  campo obrigatório recusa vazio e em branco; U+0000 e surrogate sem par são recusados; nome ambíguo: a publicação
  recusa com 422 (`templates.nomeCampo`) e a emissão responde 409 (`modelo-ambiguo`); erro de validação não grava a
  `Idempotency-Key`; `logServerErrorDetail=false` na URL do datasource, para o detalhe do servidor não ir ao log (também na query).
  Os `indexadores` da resposta saem em ordem de posição.
- *Query (`gestao-comprovantesquery`):* a leitura deixa de converter número à mão e usa a desserialização do Jackson,
  então nenhuma linha gravada derruba a listagem, inclusive as anteriores à correção. Filtros estritos: parâmetro
  repetido, NUL em `indexadorN` e codificação inválida respondem 400.
- *Portal (`gestao-comprovantesweb`):* só os tipos de `src/api/gerado/` regerados. Sem tela nova.
- *Banco (`infra/local/postgres`):* `verificar-catalogo.sql` passa a falhar quando o privilégio existe, inclusive por
  coluna. O rollback da v1.0.10 apaga as chaves de idempotência de `POST /comprovantes`; sem isso, um replay em até
  24 h devolveria 201 para um comprovante apagado. Nenhuma mudança de esquema, role ou `.env`.
- *Contrato:* `openapi.yaml` da command em 2.2.0 e da query em 1.2.1. Textos corrigidos: o `Location` do 201 aponta
  para `GET /comprovantes/{id}`, rota que ainda não existe, e o exemplo da mensagem de `size` foi alinhado ao runtime.

**Decisões (dono do produto, 2026-12-19).**

- Faixa do `INTEIRO`: ±(2^53 − 1). Acima disso, o JavaScript do portal arredonda o número em silêncio. A faixa de 64
  bits foi descartada.
- `""` em campo opcional que não é `TEXTO` é recusado com 400. A ausência se expressa com `null` ou omitindo o campo.
  Tratar `""` como `null` foi descartado.

**Não resolvido nesta fatia.** Canonicalização dos indexadores (`10.5` e `10.50`, caixa do UUID); `GET /comprovantes/{id}`;
comprovantes já gravados com dado inválido continuam no banco (a listagem os mostra). Removê-los exige superusuário e
decisão do dono do produto.

- **Provas (2026-12-19):** `mvn verify` com 429 testes na command e 312 na query, sem falha, erro ou teste ignorado;
  portal com `verificar:api`, `typecheck` e 177 testes verdes. Ponta a ponta com os dois jars e um PostgreSQL
  descartável: cada defeito acima passou a responder o previsto, e os exemplos do contrato, do README e os corpos das
  coleções Bruno da emissão deram o status documentado (por script; o Bruno em si não foi executado). Depois do rollback e
  da reaplicação da v1.0.10, a mesma `Idempotency-Key` emite um comprovante novo. O verificador do catálogo acusa
  `UPDATE`, `DELETE` e `UPDATE` por coluna concedidos à role de escrita, e volta a passar quando são revogados.
- **Auditoria (2026-12-19):** `java-revisor` (modo auditoria) APROVADO, sem achados críticos nem importantes, com a lista
  cenário → teste. Menores em aberto: segundo de salto (`23:59:60Z`) é recusado em `DATA_HORA` e o contrato não diz; faltam
  testes automatizados para `INTEIRO` em notação decimal ou exponencial (`1.0`, `1e400`) e para escape malformado na query
  string (`%ZZ`), casos conferidos à mão com as APIs de pé (400 em todos).
- **Instabilidade observada, causa não identificada:** `ErrosApiTest.lockRetido` falhou uma vez (503 em 1468 ms, com mínimo
  esperado de 1900 ms) numa execução da suíte completa. Nas execuções seguintes, completas e isoladas, respondeu em
  2043 a 2067 ms.

## 8. Próximos passos (fora de escopo)

1. ~~**Publicação**~~ entregue na change `gestao-comprovantescommand-publicacao-clone` (seção 7.1). Pendente: `ATIVO ↔ INATIVO` (inativar uma versão) não tem rota.
2. Carregador de cache (Redis/Valkey) com a role `catalogo_leitura`, lendo `vw_modelo_completo` só de versões publicadas.
3. ~~Emissão de comprovante (NoSQL) referenciando `(id_modelo, versao)`.~~ Entregue como JSONB no próprio PostgreSQL
   (schema `comprovantes`) na change `emissao-consulta-comprovantes` (seção 7.4) — sem banco NoSQL novo (decisão do dono do produto).
4. CI com os dois verificadores de banco e o `mvn verify` da query e da command (exige a imagem do banco construída).
5. Pipeline das duas aplicações. (A listagem de campos e templates da query foi entregue na change
   `gestao-comprovantesquery-listagens`.)
