# PostgreSQL 18 Local (Docker)

## Purpose

Especifica a infraestrutura local em Docker do PostgreSQL 18, incluindo extensões, inicialização sem erros, nomes isolados de outros projetos e verificação automatizada das regras do catálogo.
## Requirements
### Requirement: Subida limpa com volume vazio
O ambiente SHALL subir com `docker compose --env-file ../../../.env -f postgres-db-v18.yml up -d` a partir de volume vazio, aplicando todas as migrations sem erro, e o container MUST ficar `healthy`.

#### Scenario: Primeira subida
- **WHEN** o volume `receiptsio_pg_data` não existe e o compose é iniciado com `.env` válido
- **THEN** o log do container não contém `ERROR` de migration e `docker inspect` reporta `healthy`

### Requirement: Migrations aplicadas na ordem pretendida
Os arquivos de `migrations/` SHALL ter nomes cuja ordenação lexicográfica (a usada por `docker-entrypoint-initdb.d`) coincida com a ordem de aplicação pretendida.

#### Scenario: Ordenação lexicográfica
- **WHEN** se lista `migrations/` com `LC_ALL=C sort`
- **THEN** a ordem obtida é a mesma ordem de versões declarada no design (ex.: `v1.0.09` antes de `v1.0.10`)

### Requirement: Nomes de Docker isolados do projeto
Container, volume e rede SHALL ter nomes próprios do receiptsio (`postgres18-receiptsio`, `receiptsio_pg_data`, `receiptsio_postgres`) e MUST NOT reutilizar os nomes do projeto de origem (`postgres18-kiq`, `postgres_pg_data`, `postgres_default`).

#### Scenario: Volume legado presente na máquina
- **WHEN** o volume `postgres_pg_data` de outro projeto existe na máquina e o compose do receiptsio é iniciado
- **THEN** um volume novo `receiptsio_pg_data` é criado, as migrations do catálogo rodam e o volume legado não é alterado

### Requirement: Segredos obrigatórios vindos do .env
A senha do superusuário e as senhas dos roles de aplicação SHALL vir do `.env` da raiz; a ausência de qualquer uma MUST interromper a subida com mensagem que nomeia a variável ausente.

#### Scenario: Senha ausente
- **WHEN** o compose é iniciado sem `DB_PASSWORD` definida
- **THEN** o Compose falha antes de criar o container, citando `DB_PASSWORD`

### Requirement: Extensões disponíveis
O banco SHALL ter as extensões `pg_cron`, `pg_partman` e `vector` criadas, e `shared_preload_libraries` MUST conter `pg_partman_bgw,pg_cron`.

#### Scenario: Conferir extensões
- **WHEN** se consulta `pg_extension` e `SHOW shared_preload_libraries`
- **THEN** as três extensões aparecem e as duas bibliotecas estão carregadas

### Requirement: Roles de privilégio mínimo
O banco SHALL ter um role de leitura do catálogo (somente `SELECT` no schema do catálogo, incluindo views) e um role de escrita (`SELECT/INSERT/DELETE` e `UPDATE` coluna a coluna, sem DDL), ambos com `LOGIN` e senha definida na inicialização a partir das variáveis de ambiente do container, sem `psql -v` informado manualmente. O role de escrita MUST NOT ter `UPDATE` em `data_hora_criacao` de nenhuma tabela do catálogo. O role de escrita SHALL ter `UPDATE` na coluna `situacao` dos templates, usada pela publicação de modelo; a regra de que só a transição `RASCUNHO → PUBLICADO` é feita fica na aplicação de escrita. O role de escrita SHALL ter acesso à tabela de chaves de idempotência; o role de leitura MUST NOT ter acesso a ela.

#### Scenario: Leitura tenta escrever
- **WHEN** o role de leitura executa `INSERT` em `campo`
- **THEN** o comando é rejeitado com `permission denied`

#### Scenario: Escrita tenta DDL
- **WHEN** o role de escrita executa `DROP TABLE` em uma tabela do catálogo
- **THEN** o comando é rejeitado com `insufficient_privilege` ou por não ser dono da tabela

#### Scenario: Escrita altera data de criação
- **WHEN** o role de escrita executa `UPDATE ... SET data_hora_criacao = now()` em qualquer tabela do catálogo
- **THEN** o comando é rejeitado com `permission denied`

#### Scenario: Escrita marca template como publicado
- **WHEN** o role de escrita executa `UPDATE catalogo.template_estrutural SET situacao = 'PUBLICADO'` num template em rascunho, numa transação revertida
- **THEN** o comando é aceito

#### Scenario: Leitura consulta a view de modelo completo
- **WHEN** o role de leitura consulta `catalogo.vw_modelo_completo`
- **THEN** a consulta é aceita

#### Scenario: Leitura tenta ler chaves de idempotência
- **WHEN** o role de leitura consulta a tabela de chaves de idempotência
- **THEN** o comando é rejeitado com `permission denied`

### Requirement: Verificação automatizada das regras do catálogo
O ambiente SHALL incluir um script de verificação executável via `psql` que exercita cada cenário de `catalogo-modelos-comprovante` (exceto os de concorrência, cobertos por `verificar-concorrencia.sh`) em transação revertida e imprime o resultado por cenário. Cada cenário de rejeição MUST conferir o SQLSTATE exato esperado; um erro com outro SQLSTATE MUST ser reportado como falha, com o SQLSTATE e a mensagem obtidos. Os cenários MUST usar dados próprios que não colidam com o seed. O script MUST terminar com código de saída diferente de zero se algum cenário falhar.

#### Scenario: Banco correto
- **WHEN** o script é executado contra um banco recém-criado
- **THEN** todos os cenários reportam sucesso, o código de saída é 0 e nenhum dado permanece

#### Scenario: Regra quebrada
- **WHEN** uma constraint do catálogo é removida e o script é executado
- **THEN** o cenário correspondente reporta falha e o código de saída é diferente de zero

#### Scenario: Erro inesperado
- **WHEN** um cenário que espera `check_violation` recebe outro erro (por exemplo `foreign_key_violation`)
- **THEN** o cenário reporta falha com o SQLSTATE obtido, em vez de sucesso

### Requirement: Nome do banco e superusuário parametrizados
As migrations SHALL usar o nome do banco e o superusuário configurados no ambiente (`DB_NAME`, `DB_USER_NAME` → `POSTGRES_DB`, `POSTGRES_USER`) e MUST NOT ter `db-receiptsio` ou `docker` fixos no código.

#### Scenario: Banco com outro nome
- **WHEN** o ambiente é iniciado com volume vazio e `DB_NAME` diferente de `db-receiptsio`
- **THEN** todas as migrations rodam sem erro e `timezone`/`search_path` ficam configurados nesse banco

### Requirement: Verificação de concorrência da publicação
O ambiente SHALL incluir o script `verificar-concorrencia.sh`, que abre duas sessões reais contra o container nos dois sentidos (editar template e depois publicar; publicar e depois editar). O script MUST terminar com código ≠ 0 se algum modelo publicado ficar com template alterado depois da validação, e MUST remover os dados que criou.

#### Scenario: Corrida bloqueada
- **WHEN** o script é executado contra o banco recém-criado
- **THEN** os dois sentidos reportam `OK`, o código de saída é 0 e nenhum dado `CONC_` permanece

#### Scenario: Proteção removida
- **WHEN** os locks de linha da publicação são removidos manualmente e o script é executado
- **THEN** o script reporta `FALHA` e termina com código ≠ 0

### Requirement: Seed de inspeção
A inicialização SHALL carregar um seed que permite inspecionar o catálogo manualmente, com:
- `COMPPIX` v1 `INATIVO`, v2 `ATIVO` e v3 `RASCUNHO`, cada versão com templates próprios;
- `COMPTED` v1 `ATIVO` com indexadores nas posições 1 a 5;
- `COMPBOL` v1 `ATIVO` só com indexador 1 e v2 `RASCUNHO` sem indexador 1;
- campos compartilhados entre modelos;
- associações com e sem `descricao_campo_template`;
- templates dos modelos publicados em `PUBLICADO` e templates dos rascunhos em `RASCUNHO`.

#### Scenario: Conferir o seed
- **WHEN** se consulta `catalogo.modelo` após a subida
- **THEN** aparecem as seis versões com as situações acima

#### Scenario: Situação dos templates do seed
- **WHEN** se consultam os templates após a subida
- **THEN** os templates de `COMPPIX` v1 e v2, `COMPTED` v1 e `COMPBOL` v1 estão `PUBLICADO`, e os de `COMPPIX` v3 e `COMPBOL` v2 estão `RASCUNHO`

#### Scenario: Publicar o rascunho sem indexador 1
- **WHEN** se altera `(COMPBOL, 2)` para `ATIVO`
- **THEN** a alteração é rejeitada com mensagem que identifica o template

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

