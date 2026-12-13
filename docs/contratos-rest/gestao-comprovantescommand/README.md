# Contrato REST: gestao-comprovantescommand

API de escrita do catálogo de modelos de comprovante, para a tela web de administração montar modelos em
rascunho (campos, templates, associações e modelo). A leitura de listas e do detalhe completo continua na
`gestao-comprovantesquery`.

- `openapi.yaml`: contrato OpenAPI 3.1, **fonte da verdade**. A aplicação não leva anotações OpenAPI; os testes de
  contrato validam as respostas contra os schemas deste arquivo (networknt `json-schema-validator`, dialeto 2020-12,
  formatos como asserção), como na query.
- `bruno/`: coleção do [Bruno](https://www.usebruno.com/). Abra a pasta `bruno/` (Open Collection) e escolha o
  ambiente `local` (`baseUrl` = `http://localhost:9081`, `queryBaseUrl` = `http://localhost:9080`). Ela monta um
  modelo do zero e exercita os erros; a pasta `3-clone-e-publicacao/` clona COMPPIX, renomeia o template variável
  do clone, edita a descrição, publica (e repete a publicação com a mesma `Idempotency-Key`) e confere pela query
  que COMPPIX tem duas versões `ATIVO`. Os ids e `ETag` são encadeados por scripts. Requer o banco com as migrations
  até a v1.0.09 (seed de `infra/local/postgres`) e a query de pé (para descobrir o UUID de um template publicado do seed).

| Operação | Rota | Sucesso | Erros específicos |
|---|---|---|---|
| Criar campo | `POST /campos` | 201 + `Location` | 409 nome+tipo repetido |
| Consultar campo | `GET /campos/{idCampo}` | 200 | 404 |
| Criar template estrutural | `POST /templates-estruturais` | 201 + `Location` + `ETag` | — |
| Consultar template estrutural | `GET /templates-estruturais/{idTemplate}` | 200 + `ETag` | 404 |
| Alterar template estrutural | `PATCH /templates-estruturais/{idTemplate}` (merge patch) | 200 + `ETag` | 404; 409 publicado; 412; 428 |
| Substituir campos do estrutural | `PUT /templates-estruturais/{idTemplate}/campos` | 200 + `ETag` | 404; 409 publicado; 412; 422 campo inexistente; 428 |
| Criar template variável | `POST /templates-variaveis` | 201 + `Location` + `ETag` | — |
| Consultar template variável | `GET /templates-variaveis/{idTemplate}` | 200 + `ETag` | 404 |
| Substituir campos do variável | `PUT /templates-variaveis/{idTemplate}/campos` | 200 + `ETag` | 404; 409 publicado; 412; 422 campo inexistente; 428 |
| Alterar template variável | `PATCH /templates-variaveis/{idTemplate}` (merge patch) | 200 + `ETag` | 404; 409 publicado; 412; 428 |
| Criar modelo (sempre `RASCUNHO`, versão 1) | `POST /modelos` (sem `versao` no corpo) | 201 + `Location` + `ETag` | 409 `idModelo` já existe (o `detail` indica o clone); 422 template inexistente |
| Consultar modelo | `GET /modelos/{idModelo}/versoes/{versao}` | 200 + `ETag` | 404 |
| Alterar modelo | `PATCH /modelos/{idModelo}/versoes/{versao}` (merge patch) | 200 + `ETag` | 404; 409 publicado; 412; 422; 428 |
| Clonar versão (nova versão em `RASCUNHO`) | `POST /modelos/{idModelo}/versoes/{versao}/clones` (corpo opcional `{descricao}`) | 201 + `Location` + `ETag` | 404; 409 chave em uso; 422 versão passaria de 999 |
| Publicar versão (`RASCUNHO` → `ATIVO`) | `POST /modelos/{idModelo}/versoes/{versao}/publicacao` (sem corpo) | 200 + `ETag` | 404; 409 já publicado; 412; 422 pré-condições (em `errors[]`); 428 |

Comum a todas: 400 (com `errors[]`), 500 e 503 (com `Retry-After`); nas que recebem corpo, também 413 (> 64 KB) e
415 (`Content-Type` errado).

## Política do contrato

| Tema | Regra |
|---|---|
| Erros | `application/problem+json` (RFC 9457). 400 = formato (todos os erros juntos em `errors[]`, `parametro` = header, path ou caminho no corpo como `campos[2].ordem`); 422 = referência inexistente ou `Idempotency-Key` reutilizada com outro corpo; 404 só para o recurso do path. Nenhum corpo traz SQL, tabela, constraint ou stack. |
| Idempotência | Todo `POST` exige `Idempotency-Key` (`^[A-Za-z0-9_-]{1,64}$`). Mesma chave + mesmo corpo na mesma rota = mesma resposta (status, `Location`, `ETag`, corpo) por ≥ 24 h. Corpo diferente = 422. Sem chave = 400. Mesma chave em processamento concorrente = espera ou 409. Erro de negócio não grava a chave. |
| Concorrência | `ETag` forte `"<dataVersion>"`. `PATCH` e `PUT …/campos` exigem `If-Match`: ausente = 428, desatualizado = 412. Substituir campos incrementa a versão do template. |
| Imutabilidade | Modelo `ATIVO`/`INATIVO` e template `PUBLICADO` = 409. Nenhuma rota altera `situacao`; no corpo ela é propriedade desconhecida (400). |
| Entrada | Corpos com `additionalProperties: false` (Jackson estrito na aplicação); propriedades em camelCase. Textos: nome ≤ 100 (não em branco), descrição ≤ 1000. Lista de associações ≤ 200 itens, substituída inteira (`PUT`). |
| Merge patch | `PATCH` usa `application/merge-patch+json` (RFC 7396): ausente = inalterado; `null` em template do modelo desvincula; `null` em `descricao` do template limpa; corpo vazio = 400. |
| Limites | Corpo 64 KB (413). Pool de 5 conexões, `connectionTimeout` 2 s, `statement_timeout` 5 s, `lock_timeout` 2 s: estouro, banco fora, deadlock ou serialização = 503 + `Retry-After`, sem retry interno (o cliente repete com a mesma chave/`If-Match`). Sem quota por cliente (tráfego administrativo): 429 fica fora deste contrato. |
| Versão | Calculada pelo backend, nunca pelo cliente: `POST /modelos` cria a versão 1; o clone cria `máximo + 1` do `idModelo`, serializado por `idModelo`. Passar de 999 = 422. `versao` no corpo de `POST /modelos` é propriedade desconhecida (400). |
| Clone | Copia os dois templates (ids novos, `RASCUNHO`, mesmas associações). Campos não são copiados (catálogo global). A origem pode estar em qualquer situação. Clone não altera a origem. |
| Publicação | Não inativa as outras versões: um `idModelo` pode ter várias versões `ATIVO`. Publicar marca como `PUBLICADO` os templates ainda `RASCUNHO` da própria versão, na mesma transação, antes do modelo. |
| Compatibilidade | Campos novos só aditivos e opcionais; clientes devem tolerar valores novos em `situacao`. A v1.0.09 é BREAKING para quem supunha uma `ATIVO` por `idModelo`. |

Os exemplos do `openapi.yaml` vêm do seed (`v1.0.07`): ids de campo pela ordem de inserção (`id_transacao` = 1,
`valor` = 3, `motivo_pagamento` = 8, `chave_pix_recebedor` = 13 …). Os UUIDs de template são gerados na carga
(`uuidv7()`), então os dos exemplos são ilustrativos; a coleção Bruno descobre os reais pela query.
