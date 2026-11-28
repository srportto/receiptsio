## 0. Pré-requisito

- [x] 0.1 Arquivar a change `gestao-comprovantesquery` (concluir a auditoria 7.1 dela), porque esta change modifica a capability `consulta-catalogo-modelos`. Prova: `openspec list --json` sem `gestao-comprovantesquery` ativa e `openspec/specs/consulta-catalogo-modelos/spec.md` existente; `openspec validate gestao-comprovantescommand` sem erro.

## 1. Banco: migration v1.0.08 (agent `especialista-banco-dados`)

- [x] 1.1 Escrever primeiro os cenários novos em `infra/local/postgres/verificar-catalogo.sql`. Cenários: situação do template (padrão, CHECK, backfill do seed); rascunho sem templates aceito; publicado sem template rejeitado (`23514`); troca de ordem e de indexador na mesma transação aceita; ordem e indexador repetidos rejeitados com `SET CONSTRAINTS … IMMEDIATE` (`23505`); view com rascunho sem templates e com situação dos templates; invariante "modelo publicado ⇒ templates `PUBLICADO`"; `catalogo_escrita` sem `UPDATE (situacao)`; `catalogo_leitura` sem acesso a `chave_idempotencia`. Ajustar o cenário antigo "Modelo sem template variável" (antes era NOT NULL). Prova: o script roda contra o banco atual e **falha** nos cenários novos (RED), com a saída lida.
- [x] 1.2 Criar `infra/local/postgres/migrations/v1.0.08.-situacao-template-rascunho-sem-partes.sql` conforme design D3: coluna `situacao` + CHECK; backfill com os triggers de template desabilitados e reabilitados na mesma transação; FKs anuláveis + `ck_modelo_publicado_com_templates`; `UNIQUE` de `ordem` e `posicao_indexador` deferíveis e nomeadas; `CREATE OR REPLACE VIEW` com `LEFT JOIN` e colunas novas no fim; tabela `chave_idempotencia` com grants (`UPDATE` coluna a coluna para escrita, `REVOKE ALL` da leitura). Comentários em português. Prova: subida com volume vazio (`docker compose … down -v && up`) sem erro no log; `verificar-catalogo.sql` com exit 0 (GREEN); `verificar-concorrencia.sh` com exit 0; consulta a `pg_trigger` mostrando os triggers de template `ENABLED` (`tgenabled = 'O'`).
- [x] 1.3 Atualizar `infra/local/postgres/README.md` e `explicacao.md`: situação do template, rascunho sem partes, constraints deferidas, tabela de idempotência e a necessidade de recriar o volume. Prova: revisão do diff.

## 2. Ajuste da app query (BREAKING no contrato)

- [x] 2.1 Contrato `docs/contratos-rest/gestao-comprovantesquery/openapi.yaml`: `templateEstrutural` e `templateVariavel` como `[object, 'null']` com `situacao` (`RASCUNHO`|`PUBLICADO`), com exemplo de rascunho sem templates; atualizar o README do contrato e a requisição Bruno `06-detalhar.bru`, se ela verificar o template. Prova: o teste de contrato atual da query **falha** contra o novo schema (sem `situacao`) — RED lido.
- [x] 2.2 Adaptador `CatalogoModelosJdbc` e modelo de leitura aceitam template nulo e leem `situacao_template_*`. Prova: `mvn -q verify` em `apps/gestao-comprovantesquery` verde, com testes novos: detalhe de rascunho sem templates (inserido no teste) → 200 com templates `null`; `COMPTED` v1 com templates `PUBLICADO`; contrato válido.

## 3. Contrato da app command (agent `projetista-api`)

- [x] 3.1 Escrever `docs/contratos-rest/gestao-comprovantescommand/openapi.yaml` (OpenAPI 3.1) com todas as rotas de D7, os headers `ETag`/`If-Match`/`Idempotency-Key`/`Retry-After`/`Location`, `application/merge-patch+json` no PATCH de modelo e Problem Details (400 com `errors[]`, 404, 409, 412, 413, 422, 428, 500, 503), com exemplos tirados do seed. Prova: o contrato carrega no validador escolhido na query (teste de fumaça que lê os componentes) e a auditoria do `projetista-api` não aponta pendência bloqueante.
- [x] 3.2 Coleção Bruno em `docs/contratos-rest/gestao-comprovantescommand/bruno` (ambiente `local`, porta 9081), montando um modelo do zero: campo → templates → associações → modelo → PATCH; mais os casos 409 (template publicado), 412, 428 e o replay de idempotência. Prova: executada na tarefa 8.2.

## 4. Esqueleto da aplicação (agent `java-construtor`)

- [x] 4.1 Gerar `apps/gestao-comprovantescommand` com `criar-aplicacao-java` (Java 25 sem preview, Spring Boot 4, Maven, hexagonal, variante REST + banco com Spring Data JPA, rota `/disponibilidade`), sem Spring Security e sem springdoc; porta padrão `9081`; role `catalogo_escrita`, com senha de `DB_CATALOGO_ESCRITA_PASSWORD`; Hikari 5/2 s; `options=-c statement_timeout=5000 -c lock_timeout=2000`; `open-in-view=false`; `ddl-auto=none`; corpo máximo de 64 KB; Jackson estrito. Prova: `mvn -q verify` verde; teste de configuração com a senha ausente derruba a subida nomeando a variável; `GET /disponibilidade` 200 com o banco de pé.
- [x] 4.2 Base de testes: Testcontainers com a imagem do catálogo e as migrations até a v1.0.08 (reaproveitar o padrão `BancoDeTeste` da query), conexão com `catalogo_escrita`, cliente de API e validador de contrato. Prova: teste de fumaça conta 6 modelos do seed e 4 templates estruturais `PUBLICADO`; sem a imagem, falha com mensagem clara.

## 5. Domínio e casos de uso (TDD: teste falhando primeiro)

- [x] 5.1 Tipos de valor (`IdModelo`, `Versao`, `Ordem`, `PosicaoIndexador`, `TipoDado`, `Nome`, `Descricao`, `SituacaoTemplate`, `SituacaoModelo`) com invariantes e acúmulo de todos os erros. Prova: testes de unidade com os limites (0/1000, 0/6, 100/101 e 1000/1001 caracteres, nome em branco, tipo fora do domínio, vários erros juntos).
- [x] 5.2 Agregados `Modelo` (alterar só em `RASCUNHO`; desvincular parte) e templates (alterar e substituir associações só em `RASCUNHO`; validação da lista: campo, ordem e indexador únicos, indexador sem nulo, sem indexador no variável, até 200 itens; cálculo do diff). Prova: testes de unidade de cada regra, incluindo a troca de ordem e de indexadores e a retirada de campo.
- [x] 5.3 Casos de uso (criar e alterar modelo, criar e alterar template estrutural, criar template variável, criar campo, substituir associações, consultas) com portas simuladas: `If-Match` comparado à versão carregada (412), 404/422 para ausentes, 409 para publicado. Prova: testes de unidade por caso de uso.
- [x] 5.4 Idempotência no caso de uso de criação (D6): hash do corpo canônico, replay, 422 com corpo diferente, chave não gravada quando há erro de negócio. Prova: testes de unidade com porta simulada.

## 6. Adaptadores de persistência JPA

- [x] 6.1 Entidades e repositórios de `campo`, `modelo`, `template_*` e associações (`@Version`, `@EmbeddedId`, UUIDv7, `data_hora_criacao` não gravável, `data_hora_atualizacao` renovada), convertidos de e para o domínio. Prova: testes de integração de ida e volta sobre o seed; `UPDATE` não toca `data_hora_criacao`, verificado pelo log SQL ou pelo valor inalterado.
- [x] 6.2 Substituição da lista de associações com `OPTIMISTIC_FORCE_INCREMENT` e constraints deferidas. Prova: testes de integração com troca de ordem e de indexadores numa só chamada; retirada de campo e reaproveitamento da ordem; `data_version` do template incrementado; violação deferida no commit traduzida para 409.
- [x] 6.3 Adaptador de `chave_idempotencia` e expurgo agendado. Prova: teste de integração com duas threads e a mesma chave → um recurso só; teste do expurgo apagando chaves com mais de 24 h e mantendo as recentes.

## 7. API REST e erros

- [x] 7.1 Controllers de todas as rotas de D7, com `ETag`, `Location`, `If-Match` (428/412) e merge patch. Prova: testes de API com servidor real para cada cenário da spec `edicao-catalogo-modelos`, incluindo o template `PUBLICADO` do seed → 409 e o reaproveitamento de template publicado no `POST /modelos`.
- [x] 7.2 Tratador RFC 9457 conforme D9: 400 com `errors[]` antes do banco, 413, 422, 428, 412, 409 (inclusive `23514` do trigger), 503 com `Retry-After` e 500 genérico. Prova: testes por status; o cenário "situação divergente pega pelo banco" (template `RASCUNHO` referenciado por modelo publicado por SQL no teste) → 409; nenhum corpo contém SQL, tabela, constraint ou stack.
- [x] 7.3 Teste de contrato: toda resposta dos testes de API valida contra `openapi.yaml` da command. Prova: teste verde; prova negativa (renomear temporariamente uma propriedade quebra o teste, depois reverter).
- [x] 7.4 Garantias estáticas: sem `springdoc`, `io.swagger` ou `spring-security`; nenhuma rota escreve `situacao`. Prova: `mvn dependency:tree` e `grep` lidos, sem ocorrências.
- [x] 7.5 camelCase no contrato: teste que percorre todas as propriedades dos schemas de `openapi.yaml` da command e exige `^[a-z][a-zA-Z0-9]*$`; teste de API com corpo em `snake_case` → 400. Prova: testes verdes e prova negativa (uma propriedade `snake_case` temporária no contrato quebra o teste).

## 8. Limites, falhas e ponta a ponta

- [x] 8.1 Provas de limite e concorrência (D8, D11): dois `PATCH` com o mesmo `ETag` em paralelo → um 200 e um 412; sessão segurando `FOR UPDATE` no template → 503 em ~2 s com `Retry-After`, e o pool atende a próxima requisição; banco parado → 503; corpo acima de 64 KB → 413. Prova: testes de integração com os tempos medidos e lidos.
- [x] 8.2 Ponta a ponta: banco com volume novo, query e command de pé, coleção Bruno da command (`bru run`, ambiente `local`) e da query. Prova: todas as requisições passando, com a saída lida (sem o CLI do Bruno, as mesmas chamadas com `curl`, saída registrada). Por fim, detalhar pela query o modelo criado pela command.
- [x] 8.3 Documentação: `apps/gestao-comprovantescommand/README.md` (subida, variáveis, limites, testes, Bruno) e `IMPLEMENTACAO_SUMARIO.md` (seção da command, v1.0.08 e o próximo passo "publicação"). Prova: revisão do diff.

## 9. Auditoria

- [x] 9.1 Auditoria do `java-revisor` (modo `auditoria`) sobre `apps/gestao-comprovantescommand` e o diff de `apps/gestao-comprovantesquery`, com veredicto APROVADO. Prova: relatório do agent; pendências corrigidas e a auditoria repetida até APROVADO.
