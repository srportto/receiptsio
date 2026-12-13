## MODIFIED Requirements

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

## ADDED Requirements

### Requirement: Alterar template variável enquanto rascunho
`PATCH /templates-variaveis/{idTemplate}` (JSON Merge Patch) SHALL alterar `nome` e `descricao` de um template variável em `RASCUNHO`, com a mesma semântica do `PATCH` do template estrutural: propriedade ausente fica inalterada, `descricao: null` limpa e `nome` não aceita nulo. Template `PUBLICADO` MUST ser rejeitado com 409. Se o banco rejeitar a alteração por modelo publicado (trigger existente), a resposta MUST ser a mesma 409.

#### Scenario: Renomear template variável copiado
- **WHEN** o cliente renomeia o template variável de um rascunho recém-clonado com o `ETag` atual
- **THEN** recebe 200 com o novo nome e novo `ETag`

#### Scenario: Template variável publicado
- **WHEN** o cliente renomeia o template variável do `COMPTED` v1
- **THEN** recebe 409 informando que o template publicado é imutável

### Requirement: Clonar modelo como nova versão
`POST /modelos/{idModelo}/versoes/{versao}/clones`, com corpo `{ "descricao"?: string }`, SHALL criar, numa única transação, um modelo `RASCUNHO` com o mesmo `idModelo` e a próxima versão (requisito "Versão atribuída pelo backend"), e responder 201 com `Location`, o modelo criado e `ETag`. Para cada template da origem, o clone MUST criar um template novo do mesmo tipo, em `RASCUNHO`, com id novo, a descrição da origem e o nome da origem acrescido de ` (cópia v<N>)`, em que `<N>` é a versão nova. Se o nome resultante passar de 100 caracteres, o nome da origem é truncado antes do sufixo. O template novo MUST receber as mesmas associações da origem (`idCampo`, `ordem`, `aceitaNuloVazio`, `posicaoIndexador` e `descricaoCampoTemplate`). Os campos são referenciados, não copiados. Uma origem sem template MUST gerar um clone sem aquele template. A `descricao` do modelo novo é a informada no corpo ou, se ausente, a da origem. A origem MAY estar em qualquer situação e MUST permanecer inalterada. Uma origem inexistente MUST responder 404. Uma falha em qualquer passo MUST deixar o catálogo sem nenhum registro do clone.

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

### Requirement: Versão atribuída pelo backend
A versão de um modelo novo SHALL ser calculada pela aplicação: 1 para um `idModelo` sem versões (criação) e a maior versão existente mais 1 (clone). O cálculo e a inserção MUST ser serializados por `idModelo`, de modo que criações concorrentes do mesmo `idModelo` nunca calculem a mesma versão. Quando a próxima versão passaria de 999, a operação MUST ser rejeitada com 422 e nada muda. Esperar a serialização além do `lock_timeout` MUST responder 503 com `Retry-After`.

#### Scenario: Clones concorrentes
- **WHEN** dois clientes clonam `COMPPIX` v2 ao mesmo tempo, com chaves de idempotência diferentes, e a maior versão é a 3
- **THEN** os dois recebem 201, um com a versão 4 e outro com a 5

#### Scenario: Versões esgotadas
- **WHEN** a maior versão de um `idModelo` é 999 e o cliente o clona
- **THEN** recebe 422 informando que as versões se esgotaram, e nada é criado

### Requirement: Publicar modelo
`POST /modelos/{idModelo}/versoes/{versao}/publicacao`, sem corpo, com `If-Match` (o `ETag` do modelo) e `Idempotency-Key`, SHALL levar o modelo de `RASCUNHO` para `ATIVO` numa única transação e responder 200 com o modelo e o novo `ETag`. Antes de mudar o modelo, a publicação MUST marcar como `PUBLICADO` cada template referenciado que ainda esteja `RASCUNHO`, incrementando o `data_version` dele. Templates já `PUBLICADO` ficam como estão. A publicação MUST NOT alterar outras versões do mesmo `idModelo`. As pré-condições MUST ser verificadas pela aplicação, com os templates travados contra edição, e todas as violações MUST ser reportadas juntas em 422 com `errors[]`: template estrutural ausente (`idTemplateEstrutural`), template variável ausente (`idTemplateVariavel`) e template estrutural sem campo na posição de indexador 1 (`templateEstrutural.posicaoIndexador`). Modelo `ATIVO` ou `INATIVO` MUST responder 409. Modelo inexistente MUST responder 404. Uma rejeição pelo banco não antecipada (trigger de publicação) MUST responder 409.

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

### Requirement: Situação só muda pela publicação
A `situacao` de modelo e de template SHALL mudar apenas pela rota de publicação. Nenhum corpo de requisição MUST aceitar `situacao`: ela é propriedade desconhecida (400). Template `PUBLICADO` só nasce pela publicação de um modelo, por backfill ou por carga fora da aplicação.

#### Scenario: Tentativa de publicar pelo PATCH
- **WHEN** o cliente envia `situacao = ATIVO` no `PATCH` de modelo
- **THEN** recebe 400 e a situação não muda

## REMOVED Requirements

### Requirement: Nenhuma rota publica
**Reason**: A publicação passa a existir (`POST …/publicacao`).
**Migration**: As garantias que continuam valendo foram para o requisito "Situação só muda pela publicação". Os clientes publicam pela rota nova.
