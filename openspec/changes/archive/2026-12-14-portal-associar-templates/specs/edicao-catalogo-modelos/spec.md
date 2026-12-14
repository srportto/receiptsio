## MODIFIED Requirements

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
