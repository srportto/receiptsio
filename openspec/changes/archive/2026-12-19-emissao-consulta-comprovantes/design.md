## Context

O catálogo de modelos de comprovante está completo (portal, duas APIs Java/Spring Boot em arquitetura hexagonal, PostgreSQL 18 com migrations versionadas, roles de privilégio mínimo, verificadores). A plataforma ainda não emite nem consulta comprovantes, embora o catálogo tenha sido desenhado para isso:

- `modelo.situacao = 'ATIVO'` está documentado como "disponível para emissão de comprovante";
- `template_estrutural_campo.posicao_indexador` (1–5) existe como "chave de busca";
- o comentário de `(id_modelo, versao)` diz que é "a referência gravada nos comprovantes do NoSQL e nunca muda depois de publicada".

O contexto do projeto prevê **duas divisões de persistência**: relacional (catálogo) e transacional (comprovantes). Nenhum store transacional existe. Decisões já tomadas com o dono do produto nesta change:

1. **Persistência nesta fatia: JSONB no PostgreSQL existente** (não NoSQL novo) — ver D1;
2. **Escopo: só APIs** (command + query), sem telas no portal.

Convenções existentes que esta change herda (verificadas no código e nos contratos):

- Erros RFC 9457 (`application/problem+json`), `errors[]` agregado para erros de formato, corpo acima de 64 KB → 413, banco indisponível/pool/timeout → 503 com `Retry-After` (a aplicação não repete internamente);
- `Idempotency-Key` **obrigatória** nos POSTs, mecanismo `chave_idempotencia` (rota + chave + SHA-256 do corpo; replay grava status, `Location` e corpo; corpo diferente com a mesma chave → 422; chave em uso → 409);
- Listagem `{items, pagination}` com offset (`page` ≥ 1 padrão 1, `size` 1–100 padrão 20), ordem fixa, página além da última → 200 com `items` vazio;
- Propriedades JSON sempre camelCase; entrada estrita (propriedade desconhecida → 400); contratos (`openapi.yaml` + Bruno) são a fonte da verdade e a aplicação não contém anotações OpenAPI;
- Regra de negócio do catálogo vive na aplicação (não em triggers); CHECK/UNIQUE no banco são aceitos como rede;
- Um datasource por app: command conecta como `catalogo_escrita` (`statement_timeout=5000`, `lock_timeout=2000`), query como `catalogo_leitura`;
- Campo associado a template de modelo publicado não pode ter `nome_campo`/`tipo_dado` alterados (spec `catalogo-modelos-comprovante`); template `PUBLICADO` é imutável (trigger da v1.0.05 + aplicação).

## Goals / Non-Goals

**Goals:**

- Emitir comprovante (`POST /comprovantes`) com validação completa contra a composição do modelo, idempotência e persistência consultável;
- Consultar comprovantes emitidos (`GET /comprovantes`) com filtros por indexador e paginação offset;
- Preservar a divisão de persistências (schema novo para dados transacionais) e a imutabilidade do comprovante emitido;
- Manter o padrão do projeto: contrato primeiro, migration aditiva, verificador, comentários em português, prova executada.

**Non-Goals:**

- Telas no portal (próxima change);
- Detalhe de comprovante por id, filtros por `idModelo`/`versao`, desativação ou exclusão de comprovante;
- Autenticação, autorização, rate limiting (camada web/gateway, já fora dos contratos existentes);
- Migração física para NoSQL (D1 define o gatilho de revisão);
- Novas variáveis no `.env` ou novos containers no Docker Compose.

## Decisions

### D1 — JSONB no PostgreSQL existente, em schema `comprovantes` próprio

O comprovante é gravado em tabela `comprovantes.comprovante` (schema novo no mesmo banco) com `valores JSONB` e `indexadores JSONB`.

**Alternativas consideradas:**

- *NoSQL novo (Mongo) agora*: segue o design original, mas adiciona container, credenciais, backup, verifier e superfície operacional nova — sem volume que justifique na primeira fatia. Rejeitada.
- *Tabela dentro do schema `catalogo`*: misturaria dado referencial (imutável, versionado) com dado transacional (volumoso, crescente) e bagunçaria as concessões de role. Rejeitada.

**Por que o schema separado preserva o design:** a porta hexagonal de persistência é a fronteira — quando o gatilho de revisão chegar (volume que JSONB+GIN não atende, ou exigência de divisão física), troca-se o adaptador por um NoSQL sem tocar em caso de uso nem no contrato. O schema `comprovantes` é o limite da divisão.

### D2 — `valores` chaveado por `nomeCampo`

O corpo da emissão traz `valores` como objeto `{ "<nomeCampo>": <valor> }`.

**Alternativa considerada:** chavear por `idCampo` — rejeitada: expõe id interno no contrato e é opaco ao cliente.

**Por que é seguro:** o catálogo já garante que campo de template de modelo publicado não muda de `nome_campo` nem de `tipo_dado`. Como só se emite contra modelo `ATIVO` (versão publicada), os nomes referenciados por um comprovante emitido são estáveis para sempre. O comprovante é um registro histórico: edições futuras em modelos não publicados o afetam apenas como referência a `(id_modelo, versao)`, cujos nomes não mudam.

**Ressalva (2026-12-19):** nome estável não é nome único. O catálogo aceita dois campos com o mesmo nome e tipos diferentes; se os dois compõem o mesmo modelo, a chave `nomeCampo` é ambígua. Tratado na change `corrigir-emissao-consulta-comprovantes` (design D5).

### D3 — `indexadores` desnormalizados no momento da emissão, em forma de texto

A coluna `indexadores` é um JSONB com **posição como chave** (`{"1": "ABC", "3": "42"}`), preenchida pela aplicação no INSERT a partir de `valores`, usando as posições do template estrutural do modelo (`posicao_indexador`). **O valor é sempre gravado na forma de texto** (representação na fio do contrato: `TEXTO` como veio, `INTEIRO`/`DECIMAL` como texto canônico, `BOOLEANO` como `"true"`/`"false"`, `DATA`/`DATA_HORA` em ISO 8601, `UUID` como string).

**Por que posição como chave:** o filtro `indexador1=X` precisa funcionar **entre modelos** — o nome do campo que é indexador 1 varia de modelo para modelo, mas a posição 1–5 é domínio fixo.

**Por que forma de texto:** habilita igualdade genérica (`indexadores @> '{"1":"ABC"}'` com GIN `jsonb_path_ops`) sem o adaptador precisar saber o `tipoDado` de cada modelo. O valor tipado permanece em `valores` (fonte da verdade); `indexadores` é derivado.

**Alternativas consideradas:**

- *Filtrar `valores` diretamente com GIN*: impossível de forma genérica entre modelos (o nome da chave varia);
- *Guardar tipo no `indexadores` e comparar com `indexadores->>'N' = :v` + 5 índices btree de expressão*: funciona, mas são 5 índices e BitmapAnd para combinações; um único GIN com contenção cobre qualquer combinação de AND com um predicado só. Rejeitada por complexidade;
- *Colunas fixas `indexador_1..5`*: equivalente, porém mais rígido para evoluir (posições já são um domínio fechado no catálogo, mas JSONB mantém simetria com `valores`).

**Trade-off aceito:** igualdade é string-exata (`"0123"` ≠ `"123"`; `DECIMAL` enviado como número `10.5` ≠ string `"10.50"`). O Q1 (formato na fio) reduz esse risco; canonicização numérica fica fora da primeira fatia.

### D4 — Roles existentes estendidas ao schema `comprovantes` (sem credenciais novas)

- `catalogo_escrita`: `INSERT` em `comprovantes.*` (sem `SELECT` — por isso o `INSERT ... RETURNING` é recusado com 42501, e o adaptador lê `uuidv7()` e `now()` antes do INSERT, na mesma transação; sem `UPDATE`/`DELETE` — imutabilidade garantida também no banco);
- `catalogo_leitura`: `SELECT` em `comprovantes.*`.

Nenhuma variável nova no `.env`; um datasource por app permanece.

**Alternativa considerada:** roles novas (`comprovantes_escrita`/`comprovantes_leitura`) com segundo datasource por app — rejeitada para esta fatia: dobra pools, timeouts e portas hexagonais, e o `.env` cresce. Fica registrada como dívida com gatilho de revisão: a migração para NoSQL (D1) torna as roles de comprovante desnecessárias; se antes disso aparecer um segundo serviço transacional, revisitar.

**Débito consciente:** o nome `catalogo_escrita` escrevendo no schema `comprovantes` fica estranho. Aceito pelo ganho operacional de não tocar credenciais.

### D5 — Idempotência reaproveita `chave_idempotencia`

`POST /comprovantes` exige `Idempotency-Key` (mesma regra dos POSTs existentes: obrigatória, UUID recomendado, ausência/padrão inválido → 400 com `errors[].parametro = Idempotency-Key`). `rota` = `POST /comprovantes`. O INSERT do comprovante e o registro de idempotência (com status, `Location` e corpo para replay) acontecem na **mesma transação**. Replay devolve a resposta gravada; corpo diferente com a mesma chave → 422; chave em uso concorrente → 409 (padrão `ChaveIdempotenciaEmUso` já existente).

### D6 — Regras de negócio na aplicação; banco como rede

Seguindo a diretriz do projeto (regra nova do catálogo vai para a app, não para trigger): a validação (modelo existe/ATIVO, campo pertence à composição, tipo compatível, obrigatórios presentes, indexador não vazio) vive no caso de uso da command. O banco dá rede com: FK composta `(id_modelo, versao)` → `catalogo.modelo`, `CHECK` de formato já existentes no catálogo, ausência de grant de UPDATE/DELETE (D4) e unicidade de `(rota, chave)` em `chave_idempotencia`. **Nenhum trigger novo.**

### D7 — Forma dos recursos e semântica HTTP

- `POST /comprovantes` (recurso plano; a referência ao modelo vai no corpo) em vez de `POST /modelos/{idModelo}/versoes/{versao}/comprovantes`: o comprovante é recurso transacional próprio da plataforma, e o caminho plano mantém `Location: /comprovantes/{idComprovante}` simétrico com `GET /comprovantes`. A alternativa (sub-recurso do modelo) casaria com `…/clones` e `…/publicacao`, mas elas são operações **sobre** o modelo; emitir não é operar o catálogo.
- Sucesso: `201` + `Location` + corpo `ComprovanteEmitido` (`idComprovante`, `idModelo`, `versao`, `valores`, `indexadores`, `dataHoraEmissao`);
- `404` modelo não existe; `409` modelo existe mas não está `ATIVO` (conflito de estado, mesmo padrão de `TemplatePublicado`);
- `400` com `errors[]` agregado: campo desconhecido na composição, obrigatório ausente, tipo incompatível, indexador vazio, `Idempotency-Key` ausente/inválida, propriedade desconhecida no corpo (entrada estrita);
- `413` corpo > 64 KB; `415` mídia não suportada; `422` chave reutilizada com corpo diferente; `503` + `Retry-After` banco indisponível/pool esgotado/timeout.

### D8 — Consistência e concorrência

Validação (leituras no catálogo) e INSERT acontecem na mesma conexão da command. Janela de inconsistência considerada: o modelo pode sair de `ATIVO` entre a validação e o INSERT — **impossível nesta fatia**, porque não existe endpoint de desativação (fora do contrato da command) e a publicação só cria novas versões `ATIVO` (não rebaixa versão existente) e move template `RASCUNHO → PUBLICADO`. O INSERT segura `FOR KEY SHARE` na linha de `modelo` durante a FK — curto, compatível com `lock_timeout=2000`. **Se desativação (`ATIVO → INATIVO`) entrar em slice futura, revisitar** (revalidar no commit vs. aceitar snapshot).

### D9 — Carga, limites e recuperação (sem dependência nova)

Nenhuma dependência remota ou fila é introduzida (mesmo PostgreSQL). Proteções herdados/declarados: corpo ≤ 64 KB (413); `size` ≤ 100 na listagem; `statement_timeout`/`lock_timeout` já configurados na command; `503` + `Retry-After` quando o banco falha, **sem retry interno** — o cliente repete com a mesma `Idempotency-Key` (emissão) ou simplesmente repete a leitura (consulta). Volume esperado da primeira fatia: baixo (uso local/portal futuro); JSONB + GIN e paginação offset são suficientes — o mesmo trade-off de `GET /modelos`.

### D10 — Listagem autocontida e ordem fixa

Cada item de `GET /comprovantes` inclui `valores` completos (além de metadados e `indexadores`), para que a fatia seja demonstrável sem endpoint de detalhe. Ordem fixa: `dataHoraEmissao` decrescente, desempate `idComprovante` decrescente (`uuidv7()` é ordenado por tempo, mas a ordenação explícita pela coluna de emissão é determinística e indexável). Índice btree em `(data_hora_emissao DESC, id_comprovante DESC)` para o caminho sem filtro.

## Risks / Trade-offs

- [`indexadores` desnormalizado poder divergir do template] → Template `PUBLICADO` é imutável (trigger v1.0.05 + regra na aplicação); não existe caminho de recomputação nesta fatia. O verificador confere a forma.
- [FK跨 schema acopla `comprovantes` ao `catalogo`] → Intencional (integridade referencial); o catálogo não exclui modelos; a FK sai junto com a migração NoSQL prevista em D1.
- [Role `catalogo_escrita` escrevendo em schema `comprovantes` — débito de nomenclatura] → Registrado em D4 com gatilho de revisão explícito.
- [Valores JSONB não tipados no banco] → Validação na aplicação + contrato como fonte da verdade; conversão na borda (adaptador JDBC serializa o que o caso de uso validou).
- [Igualdade string-exata em indexadores (`"0123"` ≠ `"123"`)] → Aceito na fatia (D3); Q1 reduz o risco; canonicização fica para depois, se a necessidade real aparecer.
- [Paginação offset degrada em volume alto] → Mesmo trade-off já aceito em `GET /modelos`; cursor seria a evolução natural.
- [Corpo de replay da idempotência guarda `valores` do comprovante em `chave_idempotencia.corpo_resposta`] → Já é o padrão do mecanismo; retenção de 24 h da chave; sem dado sensível novo (mesmo conteúdo do corpo).

## Migration Plan

1. **Contratos primeiro** (fonte da verdade): `openapi.yaml` + Bruno das duas apps, resolvendo o Q1 (formato na fio) antes de qualquer código.
2. **Migration `v1.0.10`** aditiva (schema `comprovantes`, tabela, FK, índices, concessões, comentários em português) — zero impacto em dado de catálogo; roda antes das apps.
3. **Command app** (validação + emissão + idempotência) → **Query app** (listagem). Independentes entre si após a migration.
4. **Verificação**: verificador do schema `comprovantes` (extensão do `verificar-catalogo.sql` ou script novo), emissão via Bruno/curl, consulta pelos filtros, prova lida no `psql`.
5. **Rollback**: script em `infra/local/postgres/rollback` derrubando o schema `comprovantes` (dados são descartáveis nesta fatia — nenhum leitor depende deles fora das próprias APIs); apps voltam à versão anterior sem tocar o catálogo.

## Open Questions

Sem lacunas **Bloqueia**. Classificação conforme o refinamento:

- **Q1 (Ajusta — RESOLVIDA em 2026-12-19, decisão do PO):** formato na fio dos valores por `tipoDado` adotado conforme a recomendação: `TEXTO` → string; `INTEIRO` → inteiro JSON; `DECIMAL` → **string** (preserva dízimo exato e alinha com D3); `DATA` → `yyyy-mm-dd`; `DATA_HORA` → ISO 8601 com offset; `BOOLEANO` → booleano JSON; `UUID` → string RFC 4122.
- **Q2 (Ajusta — RESOLVIDA em 2026-12-19, decisão do PO):** nesta fatia vale só o limite global de 64 KB (413); limite por campo `TEXTO` só se abuso aparecer.
- **Q3 (Registra):** `GET /comprovantes/{id}` (detalhe). Gatilho de revisão: consumidor precisar de um único comprovante ou o payload da listagem ficar pesado.
- **Q4 (Registra):** filtros `idModelo`/`versao` na listagem. Gatilho: consulta "comprovantes do modelo X" virar padrão.
- **Q5 (Registra):** migração física para NoSQL. Gatilho: volume além de JSONB+GIN ou divisão física entre catálogo e transacional (D1).