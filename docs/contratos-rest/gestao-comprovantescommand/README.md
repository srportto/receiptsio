# Contrato REST: gestao-comprovantescommand

API de escrita do catálogo de modelos de comprovante, para a tela web de administração montar modelos em
rascunho (campos, templates, associações e modelo) e emitir comprovantes a partir de modelos `ATIVO`
(schema `comprovantes`). A leitura de listas e do detalhe completo continua na `gestao-comprovantesquery`.

- `openapi.yaml`: contrato OpenAPI 3.1, **fonte da verdade**. A aplicação não leva anotações OpenAPI; os testes de
  contrato validam as respostas contra os schemas deste arquivo (networknt `json-schema-validator`, dialeto 2020-12,
  formatos como asserção), como na query.
- `bruno/`: coleção do [Bruno](https://www.usebruno.com/). Abra a pasta `bruno/` (Open Collection) e escolha o
  ambiente `local` (`baseUrl` = `http://localhost:9081`, `queryBaseUrl` = `http://localhost:9080`). Ela monta um
  modelo do zero, copia um template publicado com `idTemplateOrigem` (1-montagem, 12 a 14) e exercita os erros
  (2-casos-de-erro, incluindo clone com template inexistente, 422, e com `null`, 400). A pasta `3-clone-e-publicacao/`
  clona COMPPIX, renomeia o template variável do clone, edita a descrição, publica (e repete a publicação com a mesma
  `Idempotency-Key`), confere pela query que COMPPIX tem duas versões `ATIVO` e, por último, clona COMPPIX v2 informando
  `Variáveis TED v1` (08 e 09): o estrutural é copiado e o variável só é referenciado. A pasta `4-emissao-comprovantes/`
  emite um comprovante do COMPTED v1 do seed (replay com a mesma chave, consulta pela query pelo `indexador1`, campo
  fora da composição e obrigatório ausente, 400; modelo inexistente, 404; modelo não `ATIVO`, 409; formato inválido
  por `tipoDado` no COMPPIX v2, 400 com três erros; obrigatório em branco, 400 `é obrigatório`). Os ids e `ETag` são
  encadeados por scripts, então a ordem das pastas e dos arquivos importa. Requer o banco com as migrations até a
  v1.0.10 (seed de `infra/local/postgres`; a v1.0.10 é aditiva: schema `comprovantes`) e a query de pé (para
  descobrir o UUID de um template publicado do seed e para conferir a emissão).

| Operação | Rota | Sucesso | Erros específicos |
|---|---|---|---|
| Criar campo | `POST /campos` | 201 + `Location` | 409 nome+tipo repetido |
| Consultar campo | `GET /campos/{idCampo}` | 200 | 404 |
| Criar template estrutural (vazio ou cópia, com `idTemplateOrigem` opcional) | `POST /templates-estruturais` | 201 + `Location` + `ETag` | 422 `idTemplateOrigem` inexistente ou de outro tipo; 400 `idTemplateOrigem: null` |
| Consultar template estrutural | `GET /templates-estruturais/{idTemplate}` | 200 + `ETag` | 404 |
| Alterar template estrutural | `PATCH /templates-estruturais/{idTemplate}` (merge patch) | 200 + `ETag` | 404; 409 publicado; 412; 428 |
| Substituir campos do estrutural | `PUT /templates-estruturais/{idTemplate}/campos` | 200 + `ETag` | 404; 409 publicado; 412; 422 campo inexistente; 428 |
| Criar template variável (vazio ou cópia, com `idTemplateOrigem` opcional) | `POST /templates-variaveis` | 201 + `Location` + `ETag` | 422 `idTemplateOrigem` inexistente ou de outro tipo; 400 `idTemplateOrigem: null` |
| Consultar template variável | `GET /templates-variaveis/{idTemplate}` | 200 + `ETag` | 404 |
| Substituir campos do variável | `PUT /templates-variaveis/{idTemplate}/campos` | 200 + `ETag` | 404; 409 publicado; 412; 422 campo inexistente; 428 |
| Alterar template variável | `PATCH /templates-variaveis/{idTemplate}` (merge patch) | 200 + `ETag` | 404; 409 publicado; 412; 428 |
| Criar modelo (sempre `RASCUNHO`, versão 1) | `POST /modelos` (sem `versao` no corpo) | 201 + `Location` + `ETag` | 409 `idModelo` já existe (o `detail` indica o clone); 422 template inexistente |
| Consultar modelo | `GET /modelos/{idModelo}/versoes/{versao}` | 200 + `ETag` | 404 |
| Alterar modelo | `PATCH /modelos/{idModelo}/versoes/{versao}` (merge patch) | 200 + `ETag` | 404; 409 publicado; 412; 422; 428 |
| Clonar versão (nova versão em `RASCUNHO`) | `POST /modelos/{idModelo}/versoes/{versao}/clones` (corpo opcional `{descricao, idTemplateEstrutural, idTemplateVariavel}`) | 201 + `Location` + `ETag` | 400 (`null` em qualquer propriedade, inclusive `descricao`); 404; 409 chave em uso; 422 template informado inexistente ou versão passaria de 999 |
| Publicar versão (`RASCUNHO` → `ATIVO`) | `POST /modelos/{idModelo}/versoes/{versao}/publicacao` (sem corpo) | 200 + `ETag` | 404; 409 já publicado; 412; 422 pré-condições (em `errors[]`, inclui `templates.nomeCampo`); 428 |
| Emitir comprovante (modelo `ATIVO`) | `POST /comprovantes` (corpo `{idModelo, versao, valores}`) | 201 + `Location` | 400 valor fora do formato do `tipoDado`, vazio em campo obrigatório, U+0000 ou surrogate; 404 modelo inexistente; 409 modelo não `ATIVO` ou com nomes de campo ambíguos; 422 mesma chave com corpo diferente |

Comum a todas: 400 (com `errors[]`), 500 e 503 (com `Retry-After`); nas que recebem corpo, também 413 (> 64 KB) e
415 (`Content-Type` errado).

## Emissão de comprovante

Contrato 2.2.0. `valores` é indexado pelo `nomeCampo` e cada valor segue o formato do `tipoDado` (o detalhe está em
`ValoresComprovante` no `openapi.yaml`). Valor fora do formato responde 400 com `parametro = valores.<nomeCampo>`.

| `tipoDado` | Formato aceito | Exemplo válido | Recusado (400) |
|---|---|---|---|
| `TEXTO` | texto (quebra de linha e emoji valem; U+0000 e surrogate sem par não) | `"Pagamento"` | `"a\u0000b"` |
| `INTEIRO` | inteiro JSON entre ±(2^53 − 1) | `7` | `9223372036854775808` |
| `DECIMAL` | texto com ponto, sem sinal `+`, separador de milhar nem zero à esquerda | `"150.00"` | `"1,5"`, `"1e3"`, `"007"` |
| `DATA` | `aaaa-mm-dd` de data existente | `"2028-02-29"` | `"2026-02-30"` |
| `DATA_HORA` | ISO 8601 com segundos e fuso (`Z` ou `±hh:mm`) | `"2026-12-19T14:30:00-03:00"` | `"2026-12-19T14:30"` (sem fuso) |
| `BOOLEANO` | booleano JSON | `true` | `"true"` |
| `UUID` | 8-4-4-4-12 hexadecimal, maiúsculas ou minúsculas | `"019ac9a0-7b1e-7c3d-9f00-0000000000e1"` | `"nao-uuid"` |

Vazio e nulo:

- Campo obrigatório (`aceitaNuloVazio = false`): `null`, ausente, `""` e `"  "` respondem 400 (`é obrigatório`).
- Campo opcional (`aceitaNuloVazio = true`): `null` ou ausente vale para qualquer tipo. `""` vale só para `TEXTO`;
  nos demais tipos é 400 (formato inválido).

Modelo ambíguo: quando dois campos diferentes têm o mesmo `nomeCampo` na união dos templates, a emissão responde 409
(`modelo-ambiguo`) e a publicação recusa com 422 (`templates.nomeCampo`). Modelo já publicado nessa situação se
corrige clonando e publicando de novo.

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
| Clone | Cada tipo de template é independente. Ausente no corpo: copia o da origem (id novo, `RASCUNHO`, mesmas associações); origem sem template gera clone sem ele. Informado: referencia o template existente (`RASCUNHO` ou `PUBLICADO`), sem cópia. `null` em qualquer propriedade, inclusive `descricao`, = 400 (ausente herda ou copia). Campos não são copiados (catálogo global). A origem pode estar em qualquer situação e não muda. |
| Criação por cópia | `idTemplateOrigem` (opcional, nunca nulo) no `POST` de template copia as associações de um template do mesmo tipo (`RASCUNHO` ou `PUBLICADO`), na mesma transação. Nome e descrição não são herdados; a origem não muda. Nas rotas de alteração de template é propriedade desconhecida (400). |
| Publicação | Não inativa as outras versões: um `idModelo` pode ter várias versões `ATIVO`. Publicar marca como `PUBLICADO` os templates ainda `RASCUNHO` da própria versão, na mesma transação, antes do modelo. |
| Compatibilidade | Campos novos só aditivos e opcionais; clientes devem tolerar valores novos em `situacao`. A v1.0.09 é BREAKING para quem supunha uma `ATIVO` por `idModelo`. A v1.0.10 é aditiva: novo schema `comprovantes` e a rota `POST /comprovantes`. |

Os exemplos do `openapi.yaml` vêm do seed (`v1.0.07`): ids de campo pela ordem de inserção (`id_transacao` = 1,
`valor` = 3, `motivo_pagamento` = 8, `chave_pix_recebedor` = 13 …). Os UUIDs de template são gerados na carga
(`uuidv7()`), então os dos exemplos são ilustrativos; a coleção Bruno descobre os reais pela query.
