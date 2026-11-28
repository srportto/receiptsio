## Context

O catálogo (`schema catalogo`, PostgreSQL 18) tem regras de imutabilidade em triggers (v1.0.05), roles de privilégio mínimo (v1.0.06) e um seed de inspeção (v1.0.07). A leitura já é servida por `apps/gestao-comprovantesquery` (JDBC, role `catalogo_leitura`). A escrita só existe por SQL.

Fatos que moldam o desenho:
- Templates e campos são N:N com o modelo e reutilizáveis. A cardinalidade **não muda** (decisão do dono do produto).
- O template não tem situação; "editável" é inferido por `EXISTS modelo publicado`.
- `modelo` exige as duas FKs de template (`NOT NULL`): hoje não dá para criar o modelo antes das partes.
- `UNIQUE (template, ordem)` e `UNIQUE (template, posicao_indexador)` são verificadas linha a linha. Trocar a ordem de dois campos falha no meio.
- A `vw_modelo_completo` faz `JOIN` interno com os templates; a query lê o detalhe dela.
- A role `catalogo_escrita` tem `UPDATE` coluna a coluna, com lista explícita por tabela.
- Diretriz do projeto: regra de negócio nova fica na aplicação, **sem trigger novo**. Constraints declarativas (CHECK, UNIQUE, FK) são aceitas.

Stakeholders: o administrador do catálogo (tela web), a app query (consumidora do mesmo schema), o NoSQL de comprovantes (depende da imutabilidade de `(id_modelo, versao)`).

## Goals / Non-Goals

**Goals:**
- Montar modelos em rascunho pela API: modelo, templates, campos e associações.
- Situação explícita do template, com a regra de edição na aplicação.
- Edição concorrente segura (lost update impossível) e criação idempotente.
- Evoluir o banco com o mínimo: coluna, CHECK, constraints deferíveis e view; nenhum trigger novo.

**Non-Goals:**
- Publicar modelo e ativar templates (feature futura; ver D4 para o requisito que ela herda).
- Alterar template variável, alterar campo, excluir recursos, clonar versão.
- Listagens de campos e templates (leitura: cabe à query).
- Autenticação, autorização, CORS, cache, mensageria.
- Remover os triggers da v1.0.05.

## Decisions

### D1. Hexagonal clássica com três agregados de escrita
`domain`: agregados `Modelo` (chave `ChaveModelo`, `SituacaoModelo`, referências por id aos templates), `TemplateEstrutural` e `TemplateVariavel` (raiz + lista de associações, `SituacaoTemplate`), `Campo`; tipos de valor `IdModelo`, `Versao`, `Ordem`, `PosicaoIndexador`, `TipoDado`, `Nome`, `Descricao`; exceções de domínio (`ModeloPublicadoException`, `TemplatePublicadoException`, `VersaoDesatualizadaException`, …). `application`: um caso de uso por operação da spec e portas de saída (`Modelos`, `TemplatesEstruturais`, `TemplatesVariaveis`, `Campos`, `ChavesIdempotencia`). `infrastructure`: controllers, adaptadores JPA, tratador de erros, configuração.

O template é a raiz que guarda as próprias associações: a concorrência das associações já é controlada pelo `data_version` do template (requisito existente "Lock otimista em coluna de controle dedicada"). O modelo referencia templates por id, sem navegar o objeto: alterar o modelo não trava nem carrega template.
*Alternativa:* agregado único `Modelo` contendo os templates. Descartada: com o reuso N:N, um template não pertence a um único modelo.

### D2. Persistência com Spring Data JPA (Hibernate 7), entidades só na infraestrutura
Diferente da query (D2 de lá), aqui há agregados a gravar, `@Version` e alteração de coleção. JPA traz o lock otimista e o *dirty checking* prontos. Entidades JPA ficam em `infrastructure/persistence` e são convertidas de e para o domínio, que não tem anotações.
- `@Version` em `data_version`; `data_hora_criacao` com `insertable = false, updatable = false` (o banco preenche e a role não pode alterar); `data_hora_atualizacao` renovada pela aplicação em todo UPDATE.
- Template com id UUIDv7 gerado pela aplicação (`@UuidGenerator(style = VERSION_7)`), mantendo o `DEFAULT uuidv7()` do banco para cargas SQL. Campo com `IDENTITY`.
- Associações com `@EmbeddedId (template, campo)` e `orphanRemoval`. Substituir a lista sobe a versão do template com `LockModeType.OPTIMISTIC_FORCE_INCREMENT`, mesmo quando a raiz não muda.
  - *Ajuste na implementação (tarefa 6.2):* o teste mostrou que `OPTIMISTIC_FORCE_INCREMENT` sobe a versão duas vezes quando a raiz também muda (flush + commit) e, com a raiz intacta, só incrementa no commit, devolvendo `ETag` atrasado. Adotado: substituir a lista renova `data_hora_atualizacao`, o que suja a raiz e faz o flush subir a versão exatamente 1 antes de responder; só quando a data não muda usa-se `PESSIMISTIC_FORCE_INCREMENT` (incremento imediato). Ver `subirVersao` nos adaptadores de template.
- `spring.jpa.open-in-view=false`; `ddl-auto=none`.

*Alternativa:* `JdbcClient` como na query. Descartada: reimplementaria versionamento, diff de coleção e mapeamento de chave composta à mão.

### D3. Migration `v1.0.08`: evolução mínima, sem trigger
1. `situacao TEXT NOT NULL DEFAULT 'RASCUNHO' CHECK (situacao IN ('RASCUNHO','PUBLICADO'))` em `template_estrutural` e `template_variavel`.
2. Backfill: `PUBLICADO` onde o template é referenciado por modelo `ATIVO`/`INATIVO`. O `UPDATE` passa pelo trigger `fn_template_*_imutavel`, que **rejeitaria** a alteração de template publicado. A migration desabilita só esses dois triggers durante o backfill (`ALTER TABLE … DISABLE TRIGGER trg_template_*_imutavel` / `ENABLE`), na mesma transação, com comentário explicando.
3. `modelo`: `DROP NOT NULL` nas duas FKs de template + `CHECK ck_modelo_publicado_com_templates (situacao = 'RASCUNHO' OR (id_template_estrutural IS NOT NULL AND id_template_variavel IS NOT NULL))`. A cardinalidade não muda. O trigger de publicação continua correto: com FK nula, a busca por indexador 1 não acha nada, e a CHECK rejeita antes.
4. Troca das `UNIQUE` de `ordem` e `posicao_indexador` (nas duas associações) por constraints nomeadas `DEFERRABLE INITIALLY DEFERRED`. A PK (campo único por template) continua imediata.
5. `CREATE OR REPLACE VIEW vw_modelo_completo` com `LEFT JOIN` nos templates e as colunas novas `situacao_template_estrutural` e `situacao_template_variavel` **no fim** (o `CREATE OR REPLACE` só aceita coluna nova no fim e preserva os grants).
6. Tabela `chave_idempotencia` (D6), com `GRANT UPDATE` coluna a coluna para `catalogo_escrita` e `REVOKE ALL` de `catalogo_leitura` (o `ALTER DEFAULT PRIVILEGES` da v1.0.06 daria `SELECT` a ela).

A `v1.0.06` não muda: como ela lista as colunas de `UPDATE`, a `catalogo_escrita` já fica **sem** `UPDATE (situacao)` nos templates. A feature de publicação concederá a coluna.
*Alternativas:* (a) trigger para ativar templates na publicação, descartada pela diretriz do projeto; (b) posse 1:1 de templates pelo modelo, descartada pelo dono do produto; (c) não tornar as FKs anuláveis e exigir os templates no `POST /modelos`, descartada porque inverte a ordem de montagem da tela.

### D4. A situação do template é regra da aplicação; os triggers antigos são a rede de segurança
O caso de uso carrega o template e o domínio rejeita a edição se `situacao = PUBLICADO` (409, "crie outro template"). Se a situação estiver defasada (modelo publicado por SQL sem marcar o template), o trigger da v1.0.05 rejeita com `23514`, também mapeado para 409. Assim a garantia aos comprovantes do NoSQL não depende só da aplicação.

**Contrato herdado pela feature de publicação** (registrado aqui para não se perder): ela deve, na mesma transação e **antes** de mudar o modelo para `ATIVO`, marcar os templates `PUBLICADO` incrementando `data_version`. Depois do modelo publicado, o trigger `fn_template_*_imutavel` rejeitaria o UPDATE do template. Com isso, uma edição concorrente que leu a versão anterior falha no lock otimista (412), além do FOR SHARE dos triggers.

### D5. Correlacionar = substituir a lista inteira, com constraints deferidas
`PUT …/campos` recebe a lista final. O caso de uso valida a lista inteira (ordens, campos e indexadores únicos; indexador sem nulo; teto de 200), confere a existência dos campos numa consulta só (`WHERE id_campo IN (…)`) e aplica o diff: mesmo `idCampo` vira UPDATE, novo vira INSERT, ausente vira DELETE. Toda a lista é gravada numa transação.

O Hibernate executa INSERTs antes de UPDATEs e DELETEs no flush. Sem as constraints deferidas, trocar ordem ou indexador, ou remover um campo e reaproveitar sua ordem, falharia no meio. Com elas, só o estado final é verificado, no commit.
*Alternativas:* (a) `PUT` por associação, descartada porque a troca de ordem entre dois itens exige estado intermediário inválido entre requisições; (b) ordem temporária negativa em duas passadas, descartada porque a `CHECK (ordem > 0)` impede e o truque fica escondido.
*Consequência:* a violação deferida aparece no commit (`23505` embrulhado em exceção de transação). O tratador desembrulha a causa. Como a aplicação valida a lista antes, só chega lá uma corrida com outro cliente, que o `If-Match` já tende a pegar.

### D6. Idempotência com tabela no próprio catálogo, na mesma transação
`catalogo.chave_idempotencia (rota TEXT, chave TEXT, hash_corpo TEXT, status_http SMALLINT, location TEXT, corpo_resposta JSONB, data_hora_criacao TIMESTAMPTZ DEFAULT now(), PRIMARY KEY (rota, chave))`.

Fluxo, numa transação:
1. `INSERT … ON CONFLICT DO NOTHING` da chave com o hash SHA-256 do corpo canônico.
2. Se a chave já existia: hash diferente → 422; resposta gravada → devolve a mesma (status, `Location`, corpo).
3. Se a chave é nova: cria o recurso e grava a resposta na linha da chave.
4. Commit único.

Duas requisições simultâneas com a mesma chave se serializam pela PK: a segunda espera no `INSERT` até a primeira confirmar e então repete a resposta. A espera é limitada pelo `lock_timeout` (D8). Erro de negócio (400/409/422) faz rollback e não grava a chave, então o retry reavalia. Expurgo: tarefa agendada na aplicação (`@Scheduled`, de hora em hora) apaga chaves com mais de 24 h em lotes de 1000; com várias réplicas, apagar em dobro é inofensivo.
*Alternativas:* (a) id gerado pelo cliente (`PUT /templates/{uuid}`), descartada porque não cobre `POST /campos` (identity) e confia no cliente para gerar o UUIDv7; (b) Redis, descartada por ser infraestrutura nova para tráfego administrativo; (c) job `pg_cron`, viável mas espalha a regra pelo banco, contra a diretriz.

### D7. Contrato REST
| Rota | Sucesso | Erros específicos |
|---|---|---|
| `POST /campos` | 201 + `Location` | 409 nome+tipo repetido |
| `GET /campos/{idCampo}` | 200 | 404 |
| `POST /modelos` | 201 + `Location` + `ETag` | 409 chave existente; 422 template inexistente |
| `GET /modelos/{id}/versoes/{v}` | 200 + `ETag` | 404 |
| `PATCH /modelos/{id}/versoes/{v}` (`application/merge-patch+json`) | 200 + `ETag` | 404; 409 publicado; 412; 422; 428 |
| `POST /templates-estruturais`, `POST /templates-variaveis` | 201 + `Location` + `ETag` | — |
| `GET /templates-estruturais/{id}`, `GET /templates-variaveis/{id}` | 200 + `ETag` | 404 |
| `PATCH /templates-estruturais/{id}` | 200 + `ETag` | 404; 409 publicado; 412; 428 |
| `PUT /templates-estruturais/{id}/campos`, `PUT /templates-variaveis/{id}/campos` | 200 + `ETag` | 404; 409 publicado; 412; 422 campo inexistente; 428 |

Comum a todas: 400 (com `errors[]`), 413, 500 e 503 (com `Retry-After`). Os `POST` exigem `Idempotency-Key` (400 sem ela; 422 com corpo diferente).
- `ETag` forte = `"<data_version>"` do recurso.
- 422 cobre "a requisição é válida, mas referencia algo inexistente"; 404 só vale para o recurso do path.
- Desserialização estrita: `FAIL_ON_UNKNOWN_PROPERTIES`, o que barra `situacao` no corpo.
- O contrato é escrito antes do código, em `docs/contratos-rest/gestao-comprovantescommand/` (OpenAPI 3.1 + Bruno), pelo `projetista-api`, e validado por teste como na query (mesma biblioteca `json-schema-validator`).

### D8. Limites e proteção
| Recurso | Limite | Motivo | Ao estourar |
|---|---|---|---|
| Pool Hikari | 5 conexões por instância, `connectionTimeout` 2 s | escrita administrativa, poucos editores; somar com a query (10/réplica) contra `max_connections` | 503 + `Retry-After` |
| `statement_timeout` | 5 s (opção da conexão) | nenhuma operação deveria passar disso | 503 |
| `lock_timeout` | 2 s (opção da conexão) | FOR SHARE dos triggers, linha travada, chave de idempotência em uso | 503 + `Retry-After` |
| Corpo | 64 KB | lista de 200 associações cabe com folga | 413 |
| Lista de associações | 200 itens | limita transação e diff | 400 |
| Textos | nome 100, descrição 1000 | contém payload e tela | 400 |

Deadlock (`40P01`) e falha de serialização (`40001`) → 503 + `Retry-After`, **sem retry interno**. A operação é idempotente para o cliente (`If-Match`/`Idempotency-Key`), então quem repete é ele. Sem fila, cache ou circuit breaker: uma dependência só, tráfego baixo, timeouts curtos.

### D9. Tradução de erros do banco
`23505` → 409; `23503` → 422 (fallback, porque a aplicação já confere existência antes); `23514` → 409 (trigger de imutabilidade ou CHECK não antecipada); `OptimisticLockException` → 412; `55P03`, `57014`, `40P01`, `40001`, conexão recusada e pool esgotado → 503. Nenhum corpo traz SQL, tabela ou constraint; o detalhe vai para o log.

### D10. Ajuste da query
O adaptador do detalhe aceita template nulo (as colunas da view vêm nulas e as listas vazias) e lê `situacao_template_*`. No contrato da query, `templateEstrutural` e `templateVariavel` passam a `[object, 'null']`, continuam em `required` e ganham `situacao`. É **BREAKING** para consumidores; o único previsto é a tela, ainda não construída.

### D11. Testes (prova)
- **Integração:** Testcontainers na imagem `postgres18-receiptsio-extras-partman_cron_vector:1.0`, montando as migrations (incluindo a v1.0.08), como na query. Conexão com a role real `catalogo_escrita`.
- **Unidade:** tipos de valor, regras dos agregados e validação de lista.
- **Concorrência real:** dois `PATCH` com o mesmo `ETag` (um 200, outro 412); duas criações com a mesma `Idempotency-Key` em paralelo (um recurso só); `lock_timeout` com sessão segurando `FOR UPDATE` (503 em ~2 s).
- **Banco:** `verificar-catalogo.sql` ganha os cenários novos. Os cenários de unicidade deferida usam `SET CONSTRAINTS … IMMEDIATE`, senão o rollback do script esconderia a violação.

## Risks / Trade-offs

- [`catalogo_escrita` pode inserir template já `PUBLICADO` (INSERT na tabela inteira)] → decisão do dono do produto (2026-11-28): a role **não** é alterada; a regra fica na aplicação (corpo de criação sem `situacao`, desserialização estrita, template nasce `RASCUNHO`). Qualquer escritor futuro do catálogo precisa manter essa garantia.
- [Situação do template defasada se alguém publicar por SQL] → o trigger da v1.0.05 continua bloqueando a edição (409). O `verificar-catalogo.sql` ganha uma checagem de invariante "modelo publicado ⇒ templates `PUBLICADO`", que reporta a divergência.
- [Backfill desabilitando triggers] → feito na mesma transação, só nos dois triggers de template, e reabilitado antes do commit. O teste de subida limpa confere que os triggers ficam `ENABLED`.
- [Contrato da query muda (BREAKING)] → feito na mesma change, com teste de contrato. Ainda não há consumidor em produção.
- [Erro de unicidade só no commit] → validação completa antes; o tratador desembrulha a causa; há teste dedicado.
- [`PUT` de lista apaga campo omitido por engano] → `If-Match` impede aplicar sobre versão que o cliente não viu; a lista final é devolvida na resposta.
- [Tabela de idempotência cresce] → expurgo de hora em hora; volume esperado baixo.
- [Duas aplicações escrevendo e lendo o mesmo schema] → aceito: CQRS sobre o mesmo banco. A query só lê, e o contrato de cada uma é testado.
- [Volume local existente não roda a v1.0.08] → init scripts só rodam com volume vazio. O README orienta recriar o volume (`docker compose down -v`).

## Migration Plan

1. Recriar o banco local com volume vazio: as migrations v1.0.00–v1.0.08 rodam na ordem.
2. Rodar `verificar-catalogo.sql` e `verificar-concorrencia.sh` (exit 0).
3. Subir a query (testes de contrato atualizados) e o command.

Rollback: aplicação nova, basta parar. No banco, voltar o volume ao estado anterior, recriando-o sem a v1.0.08. Ainda não há ambiente compartilhado com dados a preservar.

## Open Questions

- Formato de `nomeCampo`: o seed usa `snake_case`. A chave vira nome de propriedade no NoSQL? Se sim, vale restringir a `^[a-z][a-z0-9_]{0,99}$`. Por ora só se exige não vazio e até 100 caracteres.
- Listagem de campos e templates para a tela montar as associações: vai para a query numa change futura?
