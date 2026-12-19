# gestao-comprovantescommand

API REST de **escrita** do catálogo de modelos de comprovante (schema `catalogo` do PostgreSQL local). Atende a
tela web de administração na montagem de modelos em **rascunho**: campos, templates (estrutural e variável),
associações campo-template e o próprio modelo — e na **emissão de comprovantes** a partir de modelos `ATIVO`
(tabela `comprovantes.comprovante`, schema dedicado da migration v1.0.10). Listagens e o detalhe completo do
modelo continuam na [`gestao-comprovantesquery`](../gestao-comprovantesquery/README.md).

Java 25 (sem preview) + Spring Boot 4, arquitetura hexagonal clássica, Spring Data JPA (Hibernate 7) com as
entidades só na infraestrutura. Sem Spring Security, sem autenticação e sem CORS: esses controles são da camada
web/gateway à frente da API. A `situacao` nunca entra em corpo de requisição: ela muda só pelas rotas de publicação
(`RASCUNHO` → `ATIVO`) e de clone (que cria nova versão em `RASCUNHO`). A versão é atribuída pelo backend.

## Contrato

O contrato é artefato independente do código e está em
[`docs/contratos-rest/gestao-comprovantescommand/`](../../docs/contratos-rest/gestao-comprovantescommand/README.md)
(`openapi.yaml` + coleção do Bruno). A aplicação **não** tem anotações OpenAPI: os testes validam cada resposta
contra o `openapi.yaml` (status documentado, headers obrigatórios, `Content-Type` e schema do corpo).

| Operação | Rota | Sucesso | Erros específicos |
|---|---|---|---|
| Criar campo | `POST /campos` | 201 + `Location` | 409 nome+tipo repetido |
| Consultar campo | `GET /campos/{idCampo}` | 200 (sem `ETag`) | 404 |
| Criar template estrutural / variável | `POST /templates-estruturais`, `POST /templates-variaveis` | 201 + `Location` + `ETag` | — |
| Consultar template | `GET /templates-estruturais/{id}`, `GET /templates-variaveis/{id}` | 200 + `ETag` | 404 |
| Alterar template estrutural | `PATCH /templates-estruturais/{id}` (`application/merge-patch+json`) | 200 + `ETag` | 404; 409 publicado; 412; 428 |
| Alterar template variável | `PATCH /templates-variaveis/{id}` (`application/merge-patch+json`) | 200 + `ETag` | 404; 409 publicado; 412; 428 |
| Substituir campos do template | `PUT /templates-estruturais/{id}/campos`, `PUT /templates-variaveis/{id}/campos` (corpo `{"campos":[...]}`) | 200 + `ETag` | 404; 409 publicado; 412; 422 campo inexistente; 428 |
| Criar modelo (sempre `RASCUNHO`, versão 1, sem `versao` no corpo) | `POST /modelos` | 201 + `Location` + `ETag` | 409 `idModelo` já existe (o `detail` indica o clone); 422 template inexistente |
| Consultar modelo | `GET /modelos/{idModelo}/versoes/{versao}` | 200 + `ETag` | 404 |
| Alterar modelo | `PATCH /modelos/{idModelo}/versoes/{versao}` (`application/merge-patch+json`) | 200 + `ETag` | 404; 409 publicado; 412; 422; 428 |
| Clonar versão | `POST /modelos/{idModelo}/versoes/{versao}/clones` (corpo opcional `{descricao}`, `Content-Type: application/json`) | 201 + `Location` + `ETag` | 404; 409 chave em uso; 422 versão passaria de 999 |
| Publicar versão | `POST /modelos/{idModelo}/versoes/{versao}/publicacao` (sem corpo, `If-Match`) | 200 + `ETag` | 404; 409 já publicado; 412; 422 pré-condições em `errors[]` (inclui `templates.nomeCampo`: campos diferentes com o mesmo nome); 428 |
| Emitir comprovante | `POST /comprovantes` (corpo `{idModelo, versao, valores}`, `Idempotency-Key`) | 201 + `Location` | 400 valor fora do formato do `tipoDado`, vazio em campo obrigatório, U+0000 ou surrogate; 404 modelo inexistente; 409 modelo não `ATIVO` ou com nomes de campo ambíguos; 422 mesma chave com corpo diferente |
| Smoke | `GET /disponibilidade` | `{"aplicacao":"gestao-comprovantescommand","status":"DISPONIVEL"}` | — |
| Probes | `GET /actuator/health/liveness` e `/readiness` | o banco fica **fora** da readiness; `/actuator/health/dependencias` mostra o estado dele | — |

Na emissão, `valores` segue o formato por `tipoDado` (contrato 2.2.0): a tabela completa, e o que é vazio ou nulo em
campo obrigatório e opcional, está no [README do contrato](../../docs/contratos-rest/gestao-comprovantescommand/README.md#emissão-de-comprovante).
Formato inválido responde 400 com todos os erros em `errors[]` e nada gravado.

Comum a todas: 400 (com `errors[]`), 500 e 503 (com `Retry-After`); nas que recebem corpo, também 413 e 415.
Erros em `application/problem+json` (RFC 9457), sem SQL, tabela, constraint ou stack (a causa vai só para o log).

## Como rodar

Pré-requisito: o banco local de pé **com a migration v1.0.10** (schema `comprovantes`, aditiva, além da
v1.0.09: várias versões `ATIVO` por `idModelo`, e da v1.0.08: situação dos templates, modelo sem partes,
constraints deferidas e `chave_idempotencia`) e o `.env` da raiz preenchido. As migrations só rodam num volume
novo; se o banco já existia antes da v1.0.08, recrie o volume (apaga os dados locais):

```bash
cd infra/local/postgres
docker compose --env-file ../../../.env -f postgres-db-v18.yml down -v
docker compose --env-file ../../../.env -f postgres-db-v18.yml up -d
```

Detalhes em [`infra/local/postgres/README.md`](../../infra/local/postgres/README.md). Depois:

```bash
cd apps/gestao-comprovantescommand
set -a; . ../../.env; set +a          # carrega DB_NAME, DB_PORT e DB_CATALOGO_ESCRITA_PASSWORD
mvn spring-boot:run                    # ou: mvn clean package && java -jar target/gestao-comprovantescommand-0.0.1-SNAPSHOT.jar
curl http://localhost:9081/disponibilidade
curl -i -X POST http://localhost:9081/templates-estruturais \
  -H 'Content-Type: application/json' -H "Idempotency-Key: $(uuidgen)" \
  -d '{"nome":"Estrutura DOC v1"}'
# emissão de comprovante de um modelo ATIVO do seed (valores na forma de dados do tipoDado)
curl -i -X POST http://localhost:9081/comprovantes \
  -H 'Content-Type: application/json' -H "Idempotency-Key: $(uuidgen)" \
  -d '{"idModelo":"COMPTED","versao":1,"valores":{"id_transacao":"019ac9a0-7b1e-7c3d-8e4f-0000000000a1","conta_origem":"0001-9-00001-7","conta_destino":"0002-9-00002-5","data_efetivacao":"2026-12-19","valor":"1500.00","banco_origem":"341","agencia_origem":"1234","banco_destino":"237","agencia_destino":"5678","cpf_pagador":"321.654.987-00","status_liquidacao":"LIQUIDADO"}}'
```

Se o `.env` tiver fim de linha do Windows (CRLF), use `. <(tr -d '\r' < ../../.env)` no lugar do `. ../../.env`.

### Variáveis

| Variável | Obrigatória | Uso |
|---|---|---|
| `DB_NAME` | sim | nome do banco |
| `DB_CATALOGO_ESCRITA_PASSWORD` | sim | senha da role `catalogo_escrita` (a aplicação conecta só com ela) |
| `DB_HOST` | não (`localhost`) | host do banco |
| `DB_PORT` | não (`5432`) | porta do banco |
| `SERVER_PORT` | não (`9081`) | porta da API (a query usa a 9080) |
| `APP_IDEMPOTENCIA_EXPURGO_CRON` | não (`0 0 * * * *`) | cron do expurgo das chaves de idempotência (propriedade `app.idempotencia.expurgo.cron`; padrão: de hora em hora) |

Variável obrigatória ausente derruba a subida com mensagem que **nomeia a variável**, sem imprimir valores.

> **Porta 9081:** em algumas máquinas Windows a 8080 cai numa faixa reservada pelo sistema (Hyper-V/WSL) e o
> bind falha sem processo dono (`netsh int ipv4 show excludedportrange protocol=tcp`). Use `SERVER_PORT` para trocar.

## Privilégio mínimo

A role `catalogo_escrita` tem `SELECT`/`INSERT`/`DELETE` e `UPDATE` **coluna a coluna**: não atualiza
`data_hora_criacao`, a chave do modelo nem a `situacao` dos templates. As entidades JPA espelham isso
(`insertable`/`updatable = false`), e `situacao` só é escrita no INSERT, sempre `RASCUNHO`. Os triggers da v1.0.05
continuam como rede de segurança: alterar template referenciado por modelo publicado (mesmo com a situação defasada)
é recusado pelo banco (`23514`) e vira 409.

## Idempotência e concorrência

- **`Idempotency-Key`** (obrigatória em todo `POST`, `^[A-Za-z0-9_-]{1,64}$`): a chave vale por rota e é gravada em
  `catalogo.chave_idempotencia` **na mesma transação** da criação (`INSERT … ON CONFLICT DO NOTHING`), com o SHA-256
  do corpo canônico. Mesma chave + mesmo corpo devolve a resposta original (status, `Location`, `ETag` e corpo, os
  mesmos bytes) por pelo menos 24 h; corpo diferente → 422; sem chave → 400. Duas requisições simultâneas com a
  mesma chave se serializam pela PK (a segunda espera, limitada pelo `lock_timeout`) e criam um único recurso. Erro
  de negócio desfaz a transação e não grava a chave. O ETag do replay fica num envelope em `corpo_resposta`.
- **Expurgo:** tarefa agendada (`@Scheduled`, de hora em hora) apaga chaves com mais de 24 h em lotes de 1000; com
  várias réplicas, apagar em dobro é inofensivo.
- **`ETag` / `If-Match`:** `ETag` forte `"<dataVersion>"`. `PATCH` e `PUT …/campos` exigem `If-Match` com um único
  ETag forte: ausente → 428; desatualizado → 412; `*`, lista ou ETag fraco → 400. Substituir campos sobe a versão do
  template exatamente uma vez.
- **Merge patch:** propriedade ausente = inalterada; `null` = limpar (descrição do template) ou desvincular (template
  do modelo); `nome` do template e `descricao` do modelo não aceitam nulo.
- **Substituir campos:** a lista enviada é o estado final (mesmo `idCampo` atualiza, novo inclui, ausente sai). As
  unicidades de ordem e indexador são deferidas no banco, então trocar ordens ou indexadores entre itens numa só
  chamada funciona; violação que escape à validação aparece no commit e vira 409.

## Limites e proteções (design D8)

| Recurso | Limite | Ao estourar |
|---|---|---|
| Pool HikariCP | 5 conexões por instância (somar com a query, 10/réplica, contra o `max_connections`); espera de 2 s | 503 + `Retry-After` |
| `statement_timeout` | 5 s (opção da conexão na URL) | 503 + `Retry-After` |
| `lock_timeout` | 2 s (opção da conexão na URL) | 503 + `Retry-After`; a conexão volta ao pool |
| Corpo | 64 KB (com e sem `Content-Length`) | 413 |
| Lista de associações | 200 itens | 400 |
| Textos | `nome`/`nomeCampo` até 100 caracteres (não vazio); descrições até 1000 | 400 |
| Header | 16 KB | 431 (do servidor) |

Deadlock (`40P01`), falha de serialização (`40001`), banco fora, pool esgotado e tempos excedidos respondem 503
com `Retry-After`, **sem retry interno**: as escritas são repetíveis com segurança pela `Idempotency-Key` ou pelo
`If-Match`, então quem repete é o cliente. Credencial recusada (classe `28`) é erro de configuração: 500 com ERROR
no log. Sem fila, cache ou circuit breaker: uma dependência só, tráfego administrativo baixo, timeouts curtos.

A entrada é estrita: propriedade desconhecida (inclusive `situacao` e nomes em `snake_case`), tipo errado e valor
fora do domínio voltam juntos em `errors[]`, antes de qualquer acesso ao banco.

## Estrutura

```
br.com.srportto.gestaocomprovantescommand
├── domain/          tipos de valor (IdModelo, Versao, Nome, ...), agregados Modelo, TemplateEstrutural,
│                    TemplateVariavel, regras da lista de associações e diferença, idempotência (hash do corpo
│                    canônico), portas port/in e port/out, exceções de domínio
├── application/     um caso de uso por operação (sem anotação de framework; transação pela porta Transacao)
└── infrastructure/
    ├── web/         controllers, leitura estrita do corpo (CorpoJson), representações, ApiExceptionHandler
    ├── persistence/ entidades JPA, adaptadores das portas, TransacaoSpring (tradução de erros do banco),
    │                ChavesIdempotenciaJdbc e o expurgo agendado
    └── config/      BeansConfig, Jackson estrito, agendamento, VerificaConfiguracaoBanco
```

`domain` e `application` não importam Spring, JPA nem Jackson.

## Testes

```bash
mvn clean verify
```

Os testes de integração usam **Testcontainers** com a imagem real do catálogo e as migrations de
`infra/local/postgres/migrations` (até a v1.0.09), conectando com a role real `catalogo_escrita`. Docker precisa
estar rodando e a imagem precisa existir; se faltar, o teste falha dizendo como construí-la:

```bash
cd infra/local/postgres && docker compose --env-file ../../../.env -f postgres-db-v18.yml build
```

| Grupo | O que prova |
|---|---|
| `domain/*` | limites dos tipos de valor, acúmulo de erros, regras dos agregados, validação da lista e diferença (troca de ordem/indexador, retirada), forma canônica e hash |
| `application/usecase/*` | casos de uso com portas simuladas (rollback de verdade): 404/409/412/422, idempotência (replay, corpo diferente, chave não gravada em erro de negócio) |
| `infrastructure/persistence/*` | ida e volta sobre o seed, UUIDv7, `data_hora_criacao` intocada no UPDATE, versão +1 por substituição, violação deferida → 409, duas threads com a mesma chave → um recurso, expurgo |
| `CamposApiTest`, `ModelosApiTest`, `TemplatesApiTest`, `IdempotenciaApiTest` | cada cenário da spec de ponta a ponta, com servidor real; **toda resposta conferida contra o `openapi.yaml` pelo `ClienteApi`** |
| `ErrosApiTest`, `EntradaEstritaTest` | 400/413/415, situação divergente pega pelo trigger → 409, `FOR UPDATE` retido → 503 em ~2 s, 500 sem vazamento |
| `ConcorrenciaApiTest`, `PoolEsgotadoApiTest`, `BancoVoltaAoArApiTest`, `BancoInacessivelApiTest`, `SenhaErradaApiTest`, `ClassificacaoFalhaBancoTest` | dois `PATCH` com o mesmo `ETag` → 200 + 412; pool esgotado e banco parado → 503 e recuperação sem reiniciar; credencial recusada → 500; classificação 503 × 500 por SQLSTATE |
| `ContratoOpenApiTest`, `ContratoCamelCaseTest`, `GarantiasEstaticasTest` | validador do contrato; todas as propriedades do contrato em camelCase; sem springdoc/swagger/Spring Security e nenhuma rota escreve `situacao` |
| `ClonagemModeloApiTest`, `PublicacaoModeloApiTest`, `PublicacaoEdicaoConcorrenteApiTest` | clone copia os templates e assume `máximo + 1` (422 acima de 999); publicação faz `RASCUNHO` → `ATIVO`, marca os templates `PUBLICADO`, não inativa as outras versões, pré-condições juntas em `errors[]`, replay por `Idempotency-Key`; edição concorrente → 412 |
| `VerificaConfiguracaoBancoTest`, `DisponibilidadeApiTest`, `BancoDeTesteTest` | subida sem senha nomeia a variável; smoke, probes, role e limites da sessão; seed visível (6 modelos, 4 templates estruturais `PUBLICADO`) |

## Coleção Bruno

Abra `docs/contratos-rest/gestao-comprovantescommand/bruno` no [Bruno](https://www.usebruno.com/) e escolha o
ambiente `local` (`baseUrl` = `http://localhost:9081`, `queryBaseUrl` = `http://localhost:9080`). A pasta
`1-montagem` monta um modelo do zero (ids e `ETag` encadeados por scripts), `2-casos-de-erro` exercita os erros,
`3-clone-e-publicacao` faz o ciclo clone → renomear template → editar → publicar, com replay da publicação, e
`4-emissao-comprovantes` emite um comprovante do COMPTED v1 do seed (replay com a mesma chave, conferência pela
query pelo `indexador1` e os erros 400/404/409 da emissão, incluindo formato inválido por `tipoDado` e obrigatório em branco). A coleção **depende da query de pé na 9080** (para
descobrir o UUID de um template publicado do seed e para conferir a emissão) e do banco com a v1.0.10. Via CLI,
com as duas APIs de pé:

```bash
cd docs/contratos-rest/gestao-comprovantescommand/bruno
bru run 1-montagem --env local && bru run 2-casos-de-erro --env local && bru run 3-clone-e-publicacao --env local && bru run 4-emissao-comprovantes --env local
```
