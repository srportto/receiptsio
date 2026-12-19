## ADDED Requirements

### Requirement: Verificação efetiva dos privilégios do schema comprovantes
O `verificar-catalogo.sql` SHALL provar que `catalogo_escrita` só tem `INSERT` e que `catalogo_leitura` só tem `SELECT` em `comprovantes.comprovante`, considerando privilégio de tabela e de coluna. Cada cenário MUST falhar quando o privilégio que ele nega for concedido, sem depender da falta de outro privilégio.

#### Scenario: Banco correto
- **WHEN** o script é executado contra um banco recém-criado
- **THEN** todos os cenários do schema `comprovantes` reportam sucesso e o código de saída é 0

#### Scenario: UPDATE ou DELETE concedido à escrita
- **WHEN** se concede `UPDATE` ou `DELETE` em `comprovantes.comprovante` a `catalogo_escrita`, sem `SELECT`, e o script é executado
- **THEN** o cenário daquele comando reporta falha e o código de saída é diferente de zero

#### Scenario: UPDATE concedido em uma coluna
- **WHEN** se concede `UPDATE (valores)` a `catalogo_escrita` e o script é executado
- **THEN** ao menos um cenário reporta falha e o código de saída é diferente de zero

### Requirement: Rollback dos comprovantes sem replay órfão
O rollback da v1.0.10 SHALL apagar, na mesma transação em que remove o schema `comprovantes`, as chaves de idempotência da rota `POST /comprovantes`. As chaves das demais rotas MUST permanecer.

#### Scenario: Replay depois do rollback
- **WHEN** um comprovante é emitido com uma chave, o rollback é aplicado, a v1.0.10 é reaplicada e a mesma requisição é repetida com a mesma chave
- **THEN** um comprovante novo é emitido, em vez da resposta gravada de um comprovante que não existe mais
