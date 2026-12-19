## MODIFIED Requirements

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

## ADDED Requirements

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
