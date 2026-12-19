# emissao-comprovantes Specification

## Purpose
Especifica a emissão de comprovantes pela API de escrita a partir de modelos `ATIVO` do catálogo: validação dos valores contra a composição do modelo, idempotência, imutabilidade e persistência no schema `comprovantes`.
## Requirements
### Requirement: Contrato REST como fonte da verdade
O contrato da emissão SHALL estar em `docs/contratos-rest/gestao-comprovantescommand/openapi.yaml` (OpenAPI 3.1), e a aplicação MUST NOT conter anotações OpenAPI. Toda resposta de sucesso e de erro MUST ser válida contra os schemas desse arquivo, seguindo RFC 9457 (`application/problem+json`) nos erros.

#### Scenario: Resposta válida contra o contrato
- **WHEN** um comprovante é emitido com sucesso e os erros de emissão são provocados com dados do seed
- **THEN** o corpo de cada resposta valida contra os schemas do `openapi.yaml` (comprovante emitido e `ProblemDetails`)

#### Scenario: Aplicação sem anotações de contrato
- **WHEN** se procura `io.swagger` ou `springdoc` no código e nas dependências da aplicação
- **THEN** não há nenhuma ocorrência

### Requirement: Propriedades JSON em camelCase e entrada estrita
Todo nome de propriedade nos corpos de requisição e de resposta SHALL seguir camelCase (`^[a-z][a-zA-Z0-9]*$`), por exemplo `idModelo`, `dataHoraEmissao`, `idComprovante`. Nomes em `snake_case` do banco MUST ser convertidos no adaptador e MUST NOT aparecer no contrato. Propriedade desconhecida no corpo MUST ser rejeitada com 400.

#### Scenario: Requisição com propriedade em snake_case
- **WHEN** o cliente envia `{"id_modelo": "X", "versao": 1, "valores": {}}` em `POST /comprovantes`
- **THEN** recebe 400 apontando as propriedades desconhecidas

### Requirement: Emissão a partir de modelo ATIVO
`POST /comprovantes` com corpo `idModelo`, `versao` e `valores` SHALL emitir um comprovante quando o par `(idModelo, versao)` existir no catálogo e o modelo estiver com situação `ATIVO`. O sucesso MUST responder 201 com `Location: /comprovantes/{idComprovante}` e corpo com `idComprovante`, `idModelo`, `versao`, `valores`, `indexadores` e `dataHoraEmissao`.

#### Scenario: Emissão bem-sucedida
- **WHEN** o cliente emite um comprovante válido de um modelo `ATIVO`, enviando `Idempotency-Key`
- **THEN** recebe 201 com `Location` apontando para `/comprovantes/{idComprovante}` e o corpo completo do comprovante

#### Scenario: Modelo inexistente
- **WHEN** o par `(idModelo, versao)` não existe no catálogo
- **THEN** recebe 404 identificando o modelo informado

#### Scenario: Modelo não está ATIVO
- **WHEN** o modelo existe mas está em `RASCUNHO`
- **THEN** recebe 409 informando que o modelo não está disponível para emissão

#### Scenario: Versão retirada de um modelo com outra vigente
- **WHEN** o modelo `(idModelo, versao)` existe com situação `INATIVO` e há outra versão do mesmo `idModelo` em `ATIVO`
- **THEN** recebe 409 informando que a versão informada não está disponível para emissão

### Requirement: Valores validados contra a composição do modelo
A emissão SHALL rejeitar com 400 e `errors[]` agregado, identificando cada campo como `valores.<nomeCampo>`: (a) campo em `valores` que não pertence aos templates estrutural ou variável do modelo; (b) valor ausente, nulo, vazio ou só com espaços para campo obrigatório (`aceitaNuloVazio = false`); (c) valor incompatível com o `tipoDado` do campo, no tipo JSON ou no conteúdo; (d) valor vazio ou apenas espaços para campo indexador; (e) texto com o caractere U+0000 ou com surrogate sem par. Todos os erros de validação MUST vir juntos na mesma resposta, e nada é gravado.

O conteúdo aceito por `tipoDado` MUST ser:
- `TEXTO`: texto;
- `INTEIRO`: inteiro JSON entre −9007199254740991 e 9007199254740991;
- `DECIMAL`: texto com ponto decimal opcional, sem expoente, sinal `+`, separador de milhar nem zero à esquerda;
- `DATA`: texto `aaaa-mm-dd` de uma data existente;
- `DATA_HORA`: texto `aaaa-mm-ddThh:mm:ss`, com fração opcional e fuso obrigatório (`Z` ou `±hh:mm`), de um instante existente;
- `BOOLEANO`: booleano JSON;
- `UUID`: texto na forma 8-4-4-4-12 hexadecimal.

Em campo com `aceitaNuloVazio = true`, `null` MUST ser aceito para qualquer tipo, e texto vazio MUST ser aceito só para `TEXTO`. Um valor aceito SHALL ser gravado e devolvido exatamente como enviado.

#### Scenario: Campo desconhecido na composição
- **WHEN** `valores` traz um campo que não está nos templates do modelo
- **THEN** recebe 400 com erro que identifica o campo

#### Scenario: Campo obrigatório ausente
- **WHEN** um campo com `aceitaNuloVazio = false` não tem valor em `valores`
- **THEN** recebe 400 com erro que identifica o campo obrigatório

#### Scenario: Campo obrigatório vazio ou em branco
- **WHEN** um campo `TEXTO` com `aceitaNuloVazio = false`, que não é indexador, é enviado com `""` ou `"  "`
- **THEN** recebe 400 com erro que identifica o campo obrigatório

#### Scenario: Tipo incompatível
- **WHEN** o valor enviado não é compatível com o `tipoDado` do campo (ex.: `"abc"` para `INTEIRO`)
- **THEN** recebe 400 com erro que identifica o campo e o tipo esperado

#### Scenario: Conteúdo inválido no tipo JSON correto
- **WHEN** o cliente envia `"abc"`, `"1,5"` ou `"1e3"` para `DECIMAL`, `"2026-02-30"` para `DATA`, `"ontem"` ou `"2026-12-19T10:30:00"` (sem fuso) para `DATA_HORA`, ou `"nao-uuid"` para `UUID`
- **THEN** recebe 400 com erro que identifica o campo e o formato esperado, e nenhum comprovante é gravado

#### Scenario: Inteiro fora da faixa
- **WHEN** o cliente envia `9007199254740992` ou `9223372036854775808` para um campo `INTEIRO`
- **THEN** recebe 400 com erro que identifica o campo e a faixa aceita

#### Scenario: Limites aceitos
- **WHEN** o cliente envia `9007199254740991` para `INTEIRO`, `"-0.50"` para `DECIMAL` e `"2028-02-29"` para `DATA`
- **THEN** recebe 201 e os valores voltam iguais na resposta e em `GET /comprovantes`

#### Scenario: Texto que não pode ser guardado com fidelidade
- **WHEN** um campo `TEXTO` traz o caractere U+0000 ou um surrogate sem par
- **THEN** recebe 400 com erro que identifica o campo, e não 500 nem um valor alterado

#### Scenario: Vazio em campo opcional
- **WHEN** um campo com `aceitaNuloVazio = true` é enviado com `""`
- **THEN** é aceito se o campo é `TEXTO` e recebe 400 se é de outro tipo

#### Scenario: Indexador vazio
- **WHEN** um campo indexador é enviado com valor vazio ou apenas com espaços
- **THEN** recebe 400 com erro informando que o indexador não pode ser vazio

#### Scenario: Vários erros de uma vez
- **WHEN** o corpo viola mais de uma regra de validação
- **THEN** recebe 400 com todas as violações em `errors[]`

### Requirement: Emissão idempotente
`POST /comprovantes` MUST exigir o cabeçalho `Idempotency-Key`. A mesma chave com o mesmo corpo SHALL reproduzir a resposta gravada (status, `Location` e corpo) sem criar novo comprovante. A mesma chave com corpo diferente SHALL responder 422. Chave ausente ou fora do padrão SHALL responder 400 com `errors[].parametro = Idempotency-Key`.

#### Scenario: Replay da mesma requisição
- **WHEN** o cliente repete a emissão com a mesma `Idempotency-Key` e o mesmo corpo
- **THEN** recebe a mesma resposta gravada (201, mesmo `Location`, mesmo corpo) e existe um único comprovante no banco

#### Scenario: Chave reutilizada com corpo diferente
- **WHEN** a mesma `Idempotency-Key` chega com corpo diferente (SHA-256 divergente)
- **THEN** recebe 422

#### Scenario: Chave ausente
- **WHEN** a requisição chega sem `Idempotency-Key`
- **THEN** recebe 400 apontando `Idempotency-Key` como parâmetro

### Requirement: Comprovante emitido é imutável
O sistema SHALL NÃO oferecer atualização nem exclusão de comprovante. A role `catalogo_escrita` MUST NOT ter privilégio de `UPDATE` nem de `DELETE` no schema `comprovantes`.

#### Scenario: Banco barrava escrita por UPDATE
- **WHEN** a role `catalogo_escrita` tenta `UPDATE` em `comprovantes.comprovante` via `psql`
- **THEN** o banco rejeita com erro de privilégio insuficiente

### Requirement: Comprovante persistido com indexadores desnormalizados
Cada comprovante emitido SHALL ser persistido em `comprovantes.comprovante` com `(id_modelo, versao)` referenciando `catalogo.modelo` por FK, `valores` com todos os campos do corpo aceito e `indexadores` como objeto cuja chave é a posição do indexador no template estrutural (`"1"` a `"5"`) e cujo valor é o valor do campo na forma de texto. `data_hora_emissao` MUST ser preenchida pelo banco no INSERT.

#### Scenario: Linha persistida conforme a composição
- **WHEN** um comprovante é emitido de modelo cujo template estrutural tem indexador na posição 2 e o template variável tem campo complementar
- **THEN** a linha em `comprovantes.comprovante` traz `indexadores` com a chave `"2"` e o valor do campo na forma de texto, e `valores` com todos os campos aceitos

#### Scenario: Id gerado como UUIDv7
- **WHEN** dois comprovantes são emitidos em instantes diferentes
- **THEN** os `id_comprovante` gerados ordenam por tempo (UUIDv7 nativo do PostgreSQL 18)

### Requirement: Limite de tamanho do corpo
Requisição com corpo acima de 64 KB SHALL responder 413, no mesmo padrão dos demais POSTs da aplicação de escrita.

#### Scenario: Corpo grande demais
- **WHEN** o corpo da requisição excede 64 KB
- **THEN** recebe 413

### Requirement: Modelo com nomes de campo ambíguos não emite
Quando a união dos templates de um modelo `ATIVO` tiver dois campos diferentes com o mesmo `nomeCampo`, sem diferenciar maiúsculas de minúsculas, a emissão SHALL responder 409 informando os nomes repetidos, e nada é gravado. O mesmo campo presente nos dois templates MUST NOT ser tratado como ambíguo: vale a associação do template estrutural.

#### Scenario: Mesmo nome com tipos diferentes
- **WHEN** um modelo `ATIVO` tem `codigo` `TEXTO` no template estrutural e outro campo `codigo` `INTEIRO` em qualquer um dos dois templates, e o cliente emite um comprovante dele
- **THEN** recebe 409 que nomeia `codigo`, e nenhum comprovante é gravado

#### Scenario: Mesmo campo nos dois templates
- **WHEN** o cliente emite um comprovante de `COMPPIX` v2, que tem `data_hora_transacao` nos dois templates
- **THEN** recebe 201, e o campo é obrigatório como define o template estrutural

### Requirement: Dados do comprovante fora dos logs
A aplicação MUST NOT registrar em log conteúdo de `valores` ou de `indexadores`, inclusive quando o banco rejeita a gravação. O log de uma falha do banco SHALL manter o SQLSTATE ou a mensagem principal do erro.

#### Scenario: Banco rejeita a gravação
- **WHEN** a gravação de um comprovante é rejeitada pelo banco com um erro cujo detalhe contém a linha enviada
- **THEN** o log registra a falha sem nenhum valor do comprovante

