## MODIFIED Requirements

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
