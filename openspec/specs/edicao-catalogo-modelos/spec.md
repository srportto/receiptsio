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
`POST /modelos` com `idModelo`, `descricao` e, opcionalmente, `idTemplateEstrutural` e `idTemplateVariavel` SHALL criar o modelo sempre em `RASCUNHO`, na versão 1, e responder 201 com `Location: /modelos/{idModelo}/versoes/1`, o modelo criado e `ETag`. `idModelo` MUST casar com `^[A-Z0-9_]{1,10}$`. O corpo MUST NOT definir `versao` nem `situacao`: a versão é atribuída pelo backend. Se já existir qualquer versão do `idModelo`, a criação MUST ser rejeitada com 409, e o `detail` MUST orientar o uso do clone para criar a próxima versão. Os templates informados MAY estar em `RASCUNHO` ou `PUBLICADO`: referenciar um template publicado não o altera.

#### Scenario: Modelo sem partes
- **WHEN** o cliente cria `COMPDOC` só com a descrição
- **THEN** recebe 201 com `versao = 1`, `situacao = RASCUNHO` e os dois templates nulos

#### Scenario: Modelo com partes existentes
- **WHEN** o cliente cria um modelo novo informando um template estrutural e um variável existentes
- **THEN** recebe 201 com os dois templates referenciados

#### Scenario: Reaproveitar template publicado
- **WHEN** o cliente cria `COMPNOVO` referenciando o template estrutural do `COMPPIX` v2, que está `PUBLICADO`
- **THEN** recebe 201 e o template continua `PUBLICADO` e inalterado

#### Scenario: Modelo já existente
- **WHEN** o cliente cria `COMPPIX` e já existem versões de `COMPPIX`
- **THEN** recebe 409 com `detail` indicando o clone, e nenhuma versão é criada

#### Scenario: Versão no corpo
- **WHEN** o corpo traz `versao = 2`
- **THEN** recebe 400 apontando `versao` como propriedade desconhecida, e nada é gravado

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
`POST /templates-estruturais` e `POST /templates-variaveis`, com `nome` (obrigatório, não vazio), `descricao` (opcional) e `idTemplateOrigem` (opcional), SHALL criar o template em `RASCUNHO` e responder 201 com `Location`, o template criado e `ETag`. Sem `idTemplateOrigem`, o template MUST nascer sem campos. Com ele, MUST nascer com as mesmas associações da origem (`idCampo`, `ordem`, `aceitaNuloVazio`, `posicaoIndexador` e `descricaoCampoTemplate`), na mesma transação da criação, e a resposta MUST trazer os campos copiados. A origem MUST ser do mesmo tipo, MAY estar em `RASCUNHO` ou `PUBLICADO` e MUST permanecer inalterada, com o mesmo `ETag`. O nome e a descrição da origem MUST NOT ser herdados. Origem inexistente ou do outro tipo MUST responder 422 identificando `idTemplateOrigem`, e nada é criado. `idTemplateOrigem` informado como `null` MUST ser rejeitado com 400. O corpo MUST NOT definir `situacao`. `idTemplateOrigem` MUST NOT ser aceito nas rotas de alteração de template.

#### Scenario: Template estrutural novo
- **WHEN** o cliente cria o template estrutural `Estrutura DOC v1`
- **THEN** recebe 201 com `situacao = RASCUNHO` e `campos` vazio

#### Scenario: Template variável novo
- **WHEN** o cliente cria o template variável `Variáveis DOC v1` sem descrição
- **THEN** recebe 201 com `descricao` nula

#### Scenario: Nome em branco
- **WHEN** o cliente cria um template com `nome = "   "`
- **THEN** recebe 400 apontando `nome`

#### Scenario: Template copiado de um publicado
- **WHEN** o cliente cria o template estrutural `Estrutura DOC v1` com `idTemplateOrigem` igual ao do estrutural do `COMPPIX` v2
- **THEN** recebe 201 com `situacao = RASCUNHO`, id novo e os mesmos campos, ordens, indexadores e descrições da origem, que continua `PUBLICADO` e com o mesmo `ETag`

#### Scenario: Cópia editável e independente
- **WHEN** o cliente substitui a lista de campos do template copiado com o `ETag` devolvido na criação
- **THEN** recebe 200, e os campos da origem não mudam

#### Scenario: Descrição não herdada
- **WHEN** o cliente copia um template que tem descrição sem informar `descricao`
- **THEN** o template novo tem `descricao` nula

#### Scenario: Origem inexistente
- **WHEN** o cliente informa um `idTemplateOrigem` que não existe
- **THEN** recebe 422 identificando `idTemplateOrigem`, e nenhum template é criado

#### Scenario: Origem do outro tipo
- **WHEN** o cliente envia a `POST /templates-variaveis` o id de um template estrutural em `idTemplateOrigem`
- **THEN** recebe 422 identificando `idTemplateOrigem`

#### Scenario: Origem informada como nula
- **WHEN** o cliente cria um template com `idTemplateOrigem = null`
- **THEN** recebe 400 apontando `idTemplateOrigem`, e nenhum template é criado

#### Scenario: Retry da cópia
- **WHEN** o cliente repete a criação com origem usando a mesma `Idempotency-Key` e o mesmo corpo
- **THEN** recebe o mesmo 201 e o mesmo `idTemplate`, e existe um único template copiado

#### Scenario: Origem na alteração
- **WHEN** o cliente envia `idTemplateOrigem` no `PATCH` de um template
- **THEN** recebe 400 apontando a propriedade desconhecida, e nada muda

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
Toda rota que altera um recurso existente (`PATCH` de modelo, `PATCH` dos dois tipos de template, `PUT` de campos do template e `POST` de publicação) SHALL exigir `If-Match` com o `ETag` atual do recurso alterado (na publicação, o do modelo). O `ETag` deriva de `data_version`, que a aplicação incrementa a cada alteração. A alteração das associações MUST incrementar o `data_version` do template. A publicação MUST incrementar o `data_version` do modelo e de cada template que ela marcar como `PUBLICADO`. Toda alteração MUST renovar `data_hora_atualizacao`.

#### Scenario: Sem If-Match
- **WHEN** o cliente altera um modelo sem o header `If-Match`
- **THEN** recebe 428 e nada muda

#### Scenario: Versão desatualizada
- **WHEN** dois clientes leem o mesmo template e o segundo altera depois do primeiro, usando o `ETag` antigo
- **THEN** o segundo recebe 412 e a alteração do primeiro permanece

#### Scenario: Associações sobem a versão do template
- **WHEN** o cliente substitui a lista de campos de um template
- **THEN** o `ETag` do template muda

#### Scenario: Edição de template com ETag anterior à publicação
- **WHEN** o cliente lê o template de um rascunho, outro cliente publica o modelo, e o primeiro substitui os campos com o `ETag` lido
- **THEN** o primeiro recebe 412 ou 409, e os campos do template publicado não mudam

### Requirement: Idempotência na criação
Todo `POST` (`/campos`, `/modelos`, `/templates-estruturais`, `/templates-variaveis`, `/modelos/{idModelo}/versoes/{versao}/clones` e `/modelos/{idModelo}/versoes/{versao}/publicacao`) SHALL exigir o header `Idempotency-Key` (1 a 64 caracteres em `[A-Za-z0-9_-]`). A mesma chave com o mesmo corpo, na mesma rota (método e caminho com os valores do path), MUST devolver a resposta original sem repetir o efeito, por pelo menos 24 horas. A mesma chave com corpo diferente MUST ser rejeitada.

#### Scenario: Retry após perda da resposta
- **WHEN** o cliente repete `POST /templates-estruturais` com a mesma chave e o mesmo corpo
- **THEN** recebe o mesmo 201 e o mesmo `idTemplate`, e existe um único template criado

#### Scenario: Retry de clone
- **WHEN** o cliente repete o clone de `COMPPIX` v2 com a mesma chave e o mesmo corpo
- **THEN** recebe o mesmo 201 com a mesma versão, e só uma versão nova existe

#### Scenario: Retry de publicação
- **WHEN** o cliente repete a publicação de um modelo com a mesma chave depois de a primeira ter sido confirmada
- **THEN** recebe a mesma resposta 200 da primeira, e não 409 nem 412

#### Scenario: Chave reutilizada com outro corpo
- **WHEN** o cliente reenvia a mesma chave com outro `nome`
- **THEN** recebe 422 e nada é criado

#### Scenario: Sem chave
- **WHEN** o cliente envia `POST /campos` sem `Idempotency-Key`
- **THEN** recebe 400 apontando o header

#### Scenario: Requisições simultâneas com a mesma chave
- **WHEN** duas requisições com a mesma chave chegam ao mesmo tempo
- **THEN** só uma produz o efeito; a outra recebe a mesma resposta ou 409, e nunca há duplicata

### Requirement: Validação e limites de entrada
A aplicação SHALL validar a entrada antes do banco e reportar todos os erros de uma requisição em `errors[]` (400). Limites: `nome`, `nomeCampo` e `nome` de template com até 100 caracteres; `descricao`, `descricaoBase` e `descricaoCampoTemplate` com até 1000; corpo com até 64 KB. Campo desconhecido no corpo MUST ser rejeitado.

#### Scenario: Vários erros juntos
- **WHEN** o cliente cria um modelo com `idModelo = "comp pix"` e `descricao = "   "`
- **THEN** recebe 400 com os dois erros em `errors[]`

#### Scenario: Corpo grande demais
- **WHEN** o corpo passa de 64 KB
- **THEN** recebe 413

#### Scenario: Campo desconhecido
- **WHEN** o corpo traz uma propriedade que não existe no contrato
- **THEN** recebe 400 apontando a propriedade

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

### Requirement: Alterar template variável enquanto rascunho
`PATCH /templates-variaveis/{idTemplate}` (JSON Merge Patch) SHALL alterar `nome` e `descricao` de um template variável em `RASCUNHO`, com a mesma semântica do `PATCH` do template estrutural: propriedade ausente fica inalterada, `descricao: null` limpa e `nome` não aceita nulo. Template `PUBLICADO` MUST ser rejeitado com 409. Se o banco rejeitar a alteração por modelo publicado (trigger existente), a resposta MUST ser a mesma 409.

#### Scenario: Renomear template variável copiado
- **WHEN** o cliente renomeia o template variável de um rascunho recém-clonado com o `ETag` atual
- **THEN** recebe 200 com o novo nome e novo `ETag`

#### Scenario: Template variável publicado
- **WHEN** o cliente renomeia o template variável do `COMPTED` v1
- **THEN** recebe 409 informando que o template publicado é imutável

### Requirement: Clonar modelo como nova versão
`POST /modelos/{idModelo}/versoes/{versao}/clones`, com corpo `{ "descricao"?: string, "idTemplateEstrutural"?: uuid, "idTemplateVariavel"?: uuid }`, SHALL criar, numa única transação, um modelo `RASCUNHO` com o mesmo `idModelo` e a próxima versão (requisito "Versão atribuída pelo backend"), e responder 201 com `Location`, o modelo criado e `ETag`. Cada tipo de template é tratado de forma independente. Quando o corpo informa o template de um tipo, o clone MUST referenciar o template informado, sem copiá-lo nem alterá-lo, e MUST NOT copiar o template daquele tipo da origem; o informado MAY estar em `RASCUNHO` ou `PUBLICADO`. Um template informado que não existe MUST responder 422 identificando a propriedade, e nada é criado. Um template ou uma `descricao` informados como `null` MUST ser rejeitados com 400, identificando a propriedade. Quando o corpo não informa o template de um tipo e a origem o tem, o clone MUST criar um template novo do mesmo tipo, em `RASCUNHO`, com id novo, a descrição da origem e o nome da origem acrescido de ` (cópia v<N>)`, em que `<N>` é a versão nova. Se o nome resultante passar de 100 caracteres, o nome da origem é truncado antes do sufixo. O template novo MUST receber as mesmas associações da origem (`idCampo`, `ordem`, `aceitaNuloVazio`, `posicaoIndexador` e `descricaoCampoTemplate`). Os campos são referenciados, não copiados. Uma origem sem template, sem outro informado no corpo, MUST gerar um clone sem aquele template. A `descricao` do modelo novo é a informada no corpo ou, se ausente, a da origem. A origem MAY estar em qualquer situação e MUST permanecer inalterada. Uma origem inexistente MUST responder 404. Uma falha em qualquer passo MUST deixar o catálogo sem nenhum registro do clone.

#### Scenario: Clonar versão ativa
- **WHEN** o cliente clona `COMPPIX` v2 e a maior versão de `COMPPIX` é a 3
- **THEN** recebe 201 com `COMPPIX` v4 `RASCUNHO`, dois templates novos `RASCUNHO` com as mesmas associações do v2, e os templates do v2 continuam `PUBLICADO` e com o mesmo `ETag`

#### Scenario: Nome dos templates copiados
- **WHEN** o template estrutural da origem se chama `Estrutura PIX v2` e o clone gera a versão 4
- **THEN** o template estrutural novo se chama `Estrutura PIX v2 (cópia v4)`

#### Scenario: Nome longo truncado
- **WHEN** o template da origem tem um nome de 100 caracteres
- **THEN** o nome do template novo tem no máximo 100 caracteres e termina com ` (cópia v<N>)`

#### Scenario: Clonar rascunho sem template variável
- **WHEN** o cliente clona um rascunho que tem só o template estrutural
- **THEN** o clone tem um estrutural copiado e `idTemplateVariavel` nulo

#### Scenario: Descrição informada
- **WHEN** o cliente clona com `descricao = "PIX v4 com QR"`
- **THEN** o modelo novo tem essa descrição

#### Scenario: Editar a descrição depois do clone
- **WHEN** o cliente clona `COMPPIX` v2 sem informar `descricao` e depois envia `PATCH /modelos/COMPPIX/versoes/4` com `{ "descricao": "PIX v4 revisado" }` e o `ETag` devolvido pelo clone
- **THEN** recebe 200 com a descrição nova e um `ETag` novo, e a descrição do `COMPPIX` v2 continua a mesma

#### Scenario: Origem inexistente
- **WHEN** o cliente clona `COMPPIX` v999
- **THEN** recebe 404 e nada é criado

#### Scenario: Falha no meio do clone
- **WHEN** a gravação das associações do template variável falha depois de o template estrutural ser copiado
- **THEN** nenhum template novo nem modelo novo permanece no banco

#### Scenario: Clonar usando outro template variável
- **WHEN** o cliente clona `COMPPIX` v2 informando só `idTemplateVariavel` com o id do variável do `COMPTED` v1
- **THEN** recebe 201 com um estrutural novo copiado da origem e o variável do `COMPTED` v1 referenciado, que continua `PUBLICADO` e com o mesmo `ETag`, e nenhum template variável é criado

#### Scenario: Clonar informando os dois templates
- **WHEN** o cliente clona `COMPPIX` v2 informando os dois templates
- **THEN** recebe 201 com os dois referenciados, e nenhum template é criado

#### Scenario: Completar template que a origem não tem
- **WHEN** o cliente clona um rascunho sem template variável informando `idTemplateVariavel`
- **THEN** recebe 201 com o variável informado referenciado

#### Scenario: Template informado inexistente
- **WHEN** o cliente clona informando um `idTemplateEstrutural` que não existe
- **THEN** recebe 422 identificando `idTemplateEstrutural`, e nenhum modelo nem template é criado

#### Scenario: Template informado como nulo
- **WHEN** o cliente clona com `idTemplateVariavel: null`
- **THEN** recebe 400 apontando `idTemplateVariavel`, e nada é criado

#### Scenario: Descrição informada como nula
- **WHEN** o cliente clona com `descricao = null`
- **THEN** recebe 400 apontando `descricao`, e nada é criado

#### Scenario: Mesma chave com outro template
- **WHEN** o cliente repete o clone com a mesma `Idempotency-Key`, trocando o `idTemplateVariavel`
- **THEN** recebe 422 e nada é criado

### Requirement: Versão atribuída pelo backend
A versão de um modelo novo SHALL ser calculada pela aplicação: 1 para um `idModelo` sem versões (criação) e a maior versão existente mais 1 (clone). O cálculo e a inserção MUST ser serializados por `idModelo`, de modo que criações concorrentes do mesmo `idModelo` nunca calculem a mesma versão. Quando a próxima versão passaria de 999, a operação MUST ser rejeitada com 422 e nada muda. Esperar a serialização além do `lock_timeout` MUST responder 503 com `Retry-After`.

#### Scenario: Clones concorrentes
- **WHEN** dois clientes clonam `COMPPIX` v2 ao mesmo tempo, com chaves de idempotência diferentes, e a maior versão é a 3
- **THEN** os dois recebem 201, um com a versão 4 e outro com a 5

#### Scenario: Versões esgotadas
- **WHEN** a maior versão de um `idModelo` é 999 e o cliente o clona
- **THEN** recebe 422 informando que as versões se esgotaram, e nada é criado

### Requirement: Publicar modelo
`POST /modelos/{idModelo}/versoes/{versao}/publicacao`, sem corpo, com `If-Match` (o `ETag` do modelo) e `Idempotency-Key`, SHALL levar o modelo de `RASCUNHO` para `ATIVO` numa única transação e responder 200 com o modelo e o novo `ETag`. Antes de mudar o modelo, a publicação MUST marcar como `PUBLICADO` cada template referenciado que ainda esteja `RASCUNHO`, incrementando o `data_version` dele. Templates já `PUBLICADO` ficam como estão. A publicação MUST NOT alterar outras versões do mesmo `idModelo`. As pré-condições MUST ser verificadas pela aplicação, com os templates travados contra edição, e todas as violações MUST ser reportadas juntas em 422 com `errors[]`: template estrutural ausente (`idTemplateEstrutural`), template variável ausente (`idTemplateVariavel`), template estrutural sem campo na posição de indexador 1 (`templateEstrutural.posicaoIndexador`) e dois campos diferentes com o mesmo `nomeCampo`, sem diferenciar maiúsculas de minúsculas, na união dos dois templates (`templates.nomeCampo`, com os nomes na mensagem). O mesmo campo presente nos dois templates MUST ser aceito. Modelo `ATIVO` ou `INATIVO` MUST responder 409. Modelo inexistente MUST responder 404. Uma rejeição pelo banco não antecipada (trigger de publicação) MUST responder 409.

#### Scenario: Publicar com outra versão ativa
- **WHEN** `COMPPIX` v2 está `ATIVO` e o cliente publica `COMPPIX` v4 (rascunho completo, com indexador 1) com o `ETag` atual
- **THEN** recebe 200 com `situacao = ATIVO`, a v2 continua `ATIVO` e os dois templates da v4 ficam `PUBLICADO`

#### Scenario: Pré-condições violadas
- **WHEN** o cliente publica `COMPBOL` v2, cujo template estrutural não tem indexador na posição 1
- **THEN** recebe 422 com `errors[]` apontando `templateEstrutural.posicaoIndexador`, e o modelo e os templates não mudam

#### Scenario: Rascunho sem templates
- **WHEN** o cliente publica um rascunho sem nenhum template
- **THEN** recebe 422 com `errors[]` apontando `idTemplateEstrutural` e `idTemplateVariavel`

#### Scenario: Já publicado
- **WHEN** o cliente publica `COMPPIX` v2, que já está `ATIVO`
- **THEN** recebe 409

#### Scenario: Template compartilhado já publicado
- **WHEN** o rascunho referencia um template estrutural `PUBLICADO` de outra versão e um variável `RASCUNHO`
- **THEN** a publicação é aceita, só o variável muda para `PUBLICADO` e o estrutural fica com o mesmo `ETag`

#### Scenario: Edição concorrente
- **WHEN** uma requisição substitui os campos do template estrutural do rascunho enquanto outra o publica
- **THEN** a publicação valida o template já com a edição confirmada, ou a edição é rejeitada (409 ou 412) depois da publicação; nunca ficam as duas confirmadas sem a validação ter visto a edição

#### Scenario: Nomes de campo ambíguos
- **WHEN** o cliente publica um rascunho com indexador 1 cujos templates têm dois campos `codigo`, um `TEXTO` e outro `INTEIRO`, no mesmo template ou um em cada
- **THEN** recebe 422 com `errors[]` apontando `templates.nomeCampo` e nomeando `codigo`, e o modelo e os templates não mudam

#### Scenario: Mesmo campo nos dois templates
- **WHEN** o cliente publica um rascunho que tem o mesmo campo (mesmo `idCampo`) no template estrutural e no variável
- **THEN** a publicação é aceita

### Requirement: Situação só muda pela publicação
A `situacao` de modelo e de template SHALL mudar apenas pela rota de publicação. Nenhum corpo de requisição MUST aceitar `situacao`: ela é propriedade desconhecida (400). Template `PUBLICADO` só nasce pela publicação de um modelo, por backfill ou por carga fora da aplicação.

#### Scenario: Tentativa de publicar pelo PATCH
- **WHEN** o cliente envia `situacao = ATIVO` no `PATCH` de modelo
- **THEN** recebe 400 e a situação não muda

