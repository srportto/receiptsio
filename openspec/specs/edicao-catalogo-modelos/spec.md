# edicao-catalogo-modelos Specification

## Purpose
TBD - created by archiving change gestao-comprovantescommand. Update Purpose after archive.
## Requirements
### Requirement: Contrato REST como fonte da verdade
A aplicação `gestao-comprovantescommand` SHALL seguir o contrato OpenAPI 3.1 em `docs/contratos-rest/gestao-comprovantescommand/openapi.yaml`. Toda resposta, de sucesso ou de erro, MUST validar contra os schemas desse arquivo. A aplicação MUST NOT gerar o contrato a partir de anotações (`springdoc`/`io.swagger`).

#### Scenario: Resposta válida contra o contrato
- **WHEN** os testes de API exercitam cada rota com sucesso e com erro
- **THEN** cada corpo e status valida contra o schema correspondente do contrato

#### Scenario: Aplicação sem anotações de contrato
- **WHEN** se inspecionam as dependências e o código da aplicação
- **THEN** não há `springdoc` nem `io.swagger`

### Requirement: Propriedades JSON em camelCase
Todo nome de propriedade nos corpos de requisição e de resposta, inclusive em `errors[]` e nos itens de lista, SHALL seguir o padrão camelCase (`^[a-z][a-zA-Z0-9]*$`), por exemplo `idModelo`, `nomeCampo`, `posicaoIndexador`, `dataHoraAtualizacao`. Nomes em `snake_case` do banco MUST ser convertidos no adaptador e MUST NOT aparecer no contrato. Valores (como `nomeCampo = data_hora_transacao`) não seguem essa regra.

#### Scenario: Contrato sem snake_case
- **WHEN** se percorrem todas as propriedades dos schemas de `openapi.yaml` da command
- **THEN** todas casam com `^[a-z][a-zA-Z0-9]*$`

#### Scenario: Requisição com propriedade em snake_case
- **WHEN** o cliente envia `{"nome_campo": "x", "tipo_dado": "TEXTO"}` em `POST /campos`
- **THEN** recebe 400 apontando as propriedades desconhecidas

### Requirement: Criar campo
`POST /campos` com `nomeCampo`, `tipoDado` e `descricaoBase` (opcional) SHALL criar o campo e responder 201 com `Location: /campos/{idCampo}` e o campo criado. `tipoDado` MUST pertencer a `TEXTO`, `INTEIRO`, `DECIMAL`, `DATA`, `DATA_HORA`, `BOOLEANO`, `UUID`. A combinação de nome (sem distinguir maiúsculas) e tipo MUST ser única.

#### Scenario: Campo novo
- **WHEN** o cliente cria `codigo_autenticacao` do tipo `TEXTO`
- **THEN** recebe 201 com `idCampo` gerado e `Location` apontando para o campo

#### Scenario: Nome e tipo repetidos
- **WHEN** o cliente cria `VALOR` do tipo `DECIMAL` e o seed já tem `valor` do tipo `DECIMAL`
- **THEN** recebe 409 `application/problem+json` e nenhum campo é criado

#### Scenario: Mesmo nome com outro tipo
- **WHEN** o cliente cria `valor` do tipo `TEXTO`
- **THEN** recebe 201

#### Scenario: Tipo fora do domínio
- **WHEN** o cliente cria um campo com `tipoDado = MOEDA`
- **THEN** recebe 400 com o erro em `errors[]` apontando `tipoDado`, sem consultar o banco

### Requirement: Criar modelo em rascunho
`POST /modelos` com `idModelo`, `versao`, `descricao` e, opcionalmente, `idTemplateEstrutural` e `idTemplateVariavel` SHALL criar o modelo sempre em `RASCUNHO` e responder 201 com `Location: /modelos/{idModelo}/versoes/{versao}`, o modelo criado e `ETag`. `idModelo` MUST casar com `^[A-Z0-9_]{1,10}$` e `versao` MUST estar entre 1 e 999. O corpo MUST NOT definir `situacao`. Os templates informados MAY estar em `RASCUNHO` ou `PUBLICADO`: referenciar um template publicado não o altera.

#### Scenario: Modelo sem partes
- **WHEN** o cliente cria `COMPDOC` versão 1 só com a descrição
- **THEN** recebe 201 com `situacao = RASCUNHO` e os dois templates nulos

#### Scenario: Modelo com partes existentes
- **WHEN** o cliente cria um modelo informando um template estrutural e um variável existentes
- **THEN** recebe 201 com os dois templates referenciados

#### Scenario: Reaproveitar template publicado
- **WHEN** o cliente cria `COMPPIX` versão 4 referenciando o template estrutural do `COMPPIX` v2, que está `PUBLICADO`
- **THEN** recebe 201 e o template continua `PUBLICADO` e inalterado

#### Scenario: Chave já existente
- **WHEN** o cliente cria `COMPPIX` versão 2 e essa versão já existe
- **THEN** recebe 409 e o modelo existente não muda

#### Scenario: Template inexistente
- **WHEN** o cliente informa um `idTemplateEstrutural` que não existe
- **THEN** recebe 422 identificando `idTemplateEstrutural`

#### Scenario: Situação no corpo
- **WHEN** o corpo traz `situacao = ATIVO`
- **THEN** recebe 400 e nada é gravado

### Requirement: Alterar modelo enquanto rascunho
`PATCH /modelos/{idModelo}/versoes/{versao}` (JSON Merge Patch) SHALL alterar `descricao`, `idTemplateEstrutural` e `idTemplateVariavel` de um modelo em `RASCUNHO`. Um template informado como `null` desvincula a parte. `idModelo`, `versao` e `situacao` MUST NOT ser alteráveis por esta rota. Modelo `ATIVO` ou `INATIVO` MUST ser rejeitado.

#### Scenario: Trocar descrição e template de rascunho
- **WHEN** o cliente altera a descrição e o template estrutural de `COMPPIX` v3 (RASCUNHO) com o `ETag` atual
- **THEN** recebe 200 com os novos valores, novo `ETag` e `dataHoraAtualizacao` renovada

#### Scenario: Desvincular parte
- **WHEN** o cliente envia `idTemplateVariavel: null` para um modelo em `RASCUNHO`
- **THEN** recebe 200 com o template variável nulo

#### Scenario: Modelo publicado
- **WHEN** o cliente altera a descrição de `COMPPIX` v2 (ATIVO)
- **THEN** recebe 409 informando que o modelo publicado é imutável, e nada muda

#### Scenario: Modelo inexistente
- **WHEN** o cliente altera `COMPPIX` versão 999
- **THEN** recebe 404

### Requirement: Criar template
`POST /templates-estruturais` e `POST /templates-variaveis`, com `nome` (obrigatório, não vazio) e `descricao` (opcional), SHALL criar o template em `RASCUNHO`, sem campos, e responder 201 com `Location`, o template criado e `ETag`. O corpo MUST NOT definir `situacao`.

#### Scenario: Template estrutural novo
- **WHEN** o cliente cria o template estrutural `Estrutura DOC v1`
- **THEN** recebe 201 com `situacao = RASCUNHO` e `campos` vazio

#### Scenario: Template variável novo
- **WHEN** o cliente cria o template variável `Variáveis DOC v1` sem descrição
- **THEN** recebe 201 com `descricao` nula

#### Scenario: Nome em branco
- **WHEN** o cliente cria um template com `nome = "   "`
- **THEN** recebe 400 apontando `nome`

### Requirement: Alterar template estrutural enquanto rascunho
`PATCH /templates-estruturais/{idTemplate}` SHALL alterar `nome` e `descricao` de um template estrutural em `RASCUNHO`. Template `PUBLICADO` MUST ser rejeitado. A verificação da situação é feita pela aplicação; se o banco rejeitar a alteração por modelo publicado (trigger existente), a resposta MUST ser a mesma.

#### Scenario: Renomear rascunho
- **WHEN** o cliente renomeia o template estrutural do `COMPPIX` v3 com o `ETag` atual
- **THEN** recebe 200 com o novo nome e novo `ETag`

#### Scenario: Template publicado
- **WHEN** o cliente renomeia o template estrutural do `COMPTED` v1
- **THEN** recebe 409 informando que o template publicado é imutável e que é preciso criar outro template

#### Scenario: Situação divergente pega pelo banco
- **WHEN** um template está `RASCUNHO`, mas é referenciado por modelo publicado por SQL fora da aplicação, e o cliente o renomeia
- **THEN** recebe 409 e o nome não muda

### Requirement: Correlacionar campos com template enquanto rascunho
`PUT /templates-estruturais/{idTemplate}/campos` e `PUT /templates-variaveis/{idTemplate}/campos` SHALL substituir, numa única transação, a lista completa de associações do template. Cada item traz `idCampo`, `ordem` (≥ 1), `aceitaNuloVazio` e `descricaoCampoTemplate` (opcional). No estrutural, cada item também traz `posicaoIndexador` (1 a 5 ou nulo). Campos que ficam fora da lista deixam o template. A operação MUST ser rejeitada se o template estiver `PUBLICADO`. A lista MUST ter no máximo 200 itens. As regras de unicidade (campo, ordem e indexador por template) MUST valer para a lista final, não para estados intermediários.

#### Scenario: Incluir campos
- **WHEN** o cliente envia três campos para um template estrutural vazio em `RASCUNHO`, um deles com `posicaoIndexador = 1`
- **THEN** recebe 200 com os três campos em ordem crescente e novo `ETag` do template

#### Scenario: Trocar ordem e indexadores
- **WHEN** o cliente envia a lista atual do template com as ordens 1 e 2 trocadas entre dois campos e os indexadores 1 e 2 também trocados
- **THEN** recebe 200 e a lista final reflete a troca

#### Scenario: Retirar campo da lista
- **WHEN** o cliente envia a lista sem um campo que estava no template
- **THEN** recebe 200 e o campo deixa de compor o template

#### Scenario: Ordem repetida na lista
- **WHEN** dois itens da lista têm `ordem = 3`
- **THEN** recebe 400 apontando os itens, sem consultar o banco

#### Scenario: Campo repetido na lista
- **WHEN** o mesmo `idCampo` aparece duas vezes
- **THEN** recebe 400 apontando os itens

#### Scenario: Indexador que aceita nulo
- **WHEN** um item tem `posicaoIndexador = 1` e `aceitaNuloVazio = true`
- **THEN** recebe 400 apontando o item

#### Scenario: Indexador no template variável
- **WHEN** um item enviado ao template variável traz `posicaoIndexador`
- **THEN** recebe 400 apontando o item

#### Scenario: Campo inexistente
- **WHEN** um item referencia um `idCampo` que não existe
- **THEN** recebe 422 apontando o item e nenhuma associação muda

#### Scenario: Template publicado
- **WHEN** o cliente envia a lista para o template variável do `COMPPIX` v2
- **THEN** recebe 409 e nenhuma associação muda

#### Scenario: Mesmo campo nos dois templates
- **WHEN** o cliente inclui `data_hora_transacao` no template estrutural e no variável do mesmo modelo
- **THEN** as duas operações são aceitas

### Requirement: Consultar recurso editável
A aplicação SHALL oferecer `GET /modelos/{idModelo}/versoes/{versao}`, `GET /templates-estruturais/{idTemplate}`, `GET /templates-variaveis/{idTemplate}` e `GET /campos/{idCampo}`. Os GETs de modelo e de template devolvem o recurso com o header `ETag`; o de template inclui `situacao` e as associações em ordem crescente. Recurso inexistente MUST responder 404.

#### Scenario: Template com ETag
- **WHEN** o cliente consulta o template estrutural do `COMPPIX` v3
- **THEN** recebe 200 com `situacao = RASCUNHO`, os campos em ordem e o header `ETag`

#### Scenario: Template inexistente
- **WHEN** o cliente consulta um UUID de template que não existe
- **THEN** recebe 404

### Requirement: Concorrência otimista nas alterações
Toda rota que altera um recurso existente (`PATCH` de modelo, `PATCH` de template, `PUT` de campos do template) SHALL exigir `If-Match` com o `ETag` atual do recurso. O `ETag` deriva de `data_version`, que a aplicação incrementa a cada alteração. A alteração das associações MUST incrementar o `data_version` do template. Toda alteração MUST renovar `data_hora_atualizacao`.

#### Scenario: Sem If-Match
- **WHEN** o cliente altera um modelo sem o header `If-Match`
- **THEN** recebe 428 e nada muda

#### Scenario: Versão desatualizada
- **WHEN** dois clientes leem o mesmo template e o segundo altera depois do primeiro, usando o `ETag` antigo
- **THEN** o segundo recebe 412 e a alteração do primeiro permanece

#### Scenario: Associações sobem a versão do template
- **WHEN** o cliente substitui a lista de campos de um template
- **THEN** o `ETag` do template muda

### Requirement: Idempotência na criação
Todo `POST` de criação (`/campos`, `/modelos`, `/templates-estruturais`, `/templates-variaveis`) SHALL exigir o header `Idempotency-Key` (1 a 64 caracteres em `[A-Za-z0-9_-]`). A mesma chave com o mesmo corpo, na mesma rota, MUST devolver a resposta original sem criar nada novo, por pelo menos 24 horas. A mesma chave com corpo diferente MUST ser rejeitada.

#### Scenario: Retry após perda da resposta
- **WHEN** o cliente repete `POST /templates-estruturais` com a mesma chave e o mesmo corpo
- **THEN** recebe o mesmo 201 e o mesmo `idTemplate`, e existe um único template criado

#### Scenario: Chave reutilizada com outro corpo
- **WHEN** o cliente reenvia a mesma chave com outro `nome`
- **THEN** recebe 422 e nada é criado

#### Scenario: Sem chave
- **WHEN** o cliente envia `POST /campos` sem `Idempotency-Key`
- **THEN** recebe 400 apontando o header

#### Scenario: Requisições simultâneas com a mesma chave
- **WHEN** duas requisições com a mesma chave chegam ao mesmo tempo
- **THEN** só uma cria o recurso; a outra recebe a mesma resposta ou 409, e nunca há duplicata

### Requirement: Validação e limites de entrada
A aplicação SHALL validar a entrada antes do banco e reportar todos os erros de uma requisição em `errors[]` (400). Limites: `nome`, `nomeCampo` e `nome` de template com até 100 caracteres; `descricao`, `descricaoBase` e `descricaoCampoTemplate` com até 1000; corpo com até 64 KB. Campo desconhecido no corpo MUST ser rejeitado.

#### Scenario: Vários erros juntos
- **WHEN** o cliente cria um modelo com `idModelo = "comp pix"` e `versao = 0`
- **THEN** recebe 400 com os dois erros em `errors[]`

#### Scenario: Corpo grande demais
- **WHEN** o corpo passa de 64 KB
- **THEN** recebe 413

#### Scenario: Campo desconhecido
- **WHEN** o corpo traz uma propriedade que não existe no contrato
- **THEN** recebe 400 apontando a propriedade

### Requirement: Nenhuma rota publica
A aplicação MUST NOT oferecer rota que altere a `situacao` de modelo ou de template. Nesta versão, um template `PUBLICADO` só existe por backfill ou por carga fora da aplicação.

#### Scenario: Tentativa de publicar pelo PATCH
- **WHEN** o cliente envia `situacao = ATIVO` no `PATCH` de modelo
- **THEN** recebe 400 e a situação não muda

### Requirement: Escrita pela role de privilégio mínimo
A aplicação SHALL conectar com a role `catalogo_escrita`, com senha vinda de `DB_CATALOGO_ESCRITA_PASSWORD`. A falta da variável MUST derrubar a subida com mensagem que nomeia a variável, sem imprimir valores.

#### Scenario: Senha ausente
- **WHEN** a aplicação sobe sem `DB_CATALOGO_ESCRITA_PASSWORD`
- **THEN** a subida falha e o log nomeia a variável

#### Scenario: Aplicação saudável
- **WHEN** o banco está de pé e o cliente chama `GET /disponibilidade`
- **THEN** recebe 200

### Requirement: Indisponibilidade, conflito de banco e erros inesperados
Os erros SHALL seguir a RFC 9457 sem vazar SQL, nome de tabela, stack ou credencial. Banco indisponível, pool esgotado, tempo de consulta ou de lock excedido e deadlock MUST responder 503 com `Retry-After`. Violação de unicidade ou de regra do banco não antecipada pela aplicação MUST responder 409. Qualquer outro erro MUST responder 500 genérico.

#### Scenario: Banco indisponível
- **WHEN** o banco está parado e o cliente cria um template
- **THEN** recebe 503 com `Retry-After`

#### Scenario: Lock retido
- **WHEN** outra sessão segura o lock da linha do template além do tempo limite de lock e o cliente altera o template
- **THEN** recebe 503 com `Retry-After` e a conexão volta ao pool

#### Scenario: Falha inesperada
- **WHEN** ocorre um erro não mapeado
- **THEN** recebe 500 sem detalhes internos, que ficam registrados só no log

### Requirement: Sem segurança embutida
A aplicação MUST NOT incluir Spring Security nem configuração de CORS; autenticação e autorização cabem à camada web/gateway.

#### Scenario: Dependências
- **WHEN** se inspeciona `mvn dependency:tree`
- **THEN** não há `spring-security`

