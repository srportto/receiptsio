## 1. Banco

- [x] 1.1 Escrever `infra/local/postgres/migrations/v1.0.09.-varias-versoes-ativas-e-publicacao.sql` (design D1): numa transação, `DROP INDEX catalogo.uk_modelo_ativo` e `GRANT UPDATE (situacao)` nos dois templates para `catalogo_escrita`, com comentários em português. Prova: subir o banco com volume vazio (`docker compose -f infra/local/postgres/postgres-db-v18.yml up`) e ler o log sem erro; `\d catalogo.modelo` sem `uk_modelo_ativo`; `\dp catalogo.template_estrutural` com `situacao` no `UPDATE` da escrita.
- [x] 1.2 Atualizar `verificar-catalogo.sql` (design D8): "Duas versões ativas" passa a esperar sucesso; sai "Troca de versão vigente"; "Resolver vigente" vira "Listar ativas" (duas versões, ordem decrescente); "Escrita tenta publicar template" vira "Escrita marca template como publicado" (aceito); nova checagem de invariante "modelo publicado ⇒ templates `PUBLICADO`". Prova: o script roda contra o banco novo com todos os cenários OK e saída 0. Prova negativa: recriar `uk_modelo_ativo` à mão faz "Duas versões ativas" falhar com saída ≠ 0.
- [x] 1.3 Rodar `verificar-concorrencia.sh`. Prova: os dois sentidos dão `OK` (os triggers de publicação não mudaram).
- [x] 1.4 Revisar os textos do banco (`exemplos-queries.sql`, `explicacao.md` incluindo o ponteiro `:vigente` do cache, `README.md`) para a regra de várias ativas. Prova: `grep -n -i "vigente\|uma versão ATIVO\|uk_modelo_ativo"` em `infra/local/postgres` só devolve ocorrências históricas explicadas (migrations antigas).

## 2. Contrato

- [x] 2.1 Atualizar `docs/contratos-rest/gestao-comprovantescommand/openapi.yaml`: `ModeloCriacao` sem `versao` (BREAKING) e 409 com orientação de clone; `POST /modelos/{idModelo}/versoes/{versao}/publicacao` (sem corpo, `If-Match`, `Idempotency-Key`, 200/404/409/412/422/428/503); `POST /modelos/{idModelo}/versoes/{versao}/clones` (`ClonagemModelo` com `descricao` opcional, 201/404/422/503); `PATCH /templates-variaveis/{idTemplate}`; descrição de `SituacaoModelo` sem "vigente"; o "Fora de escopo" do `info.description` atualizado. Prova: o teste de contrato existente continua verde, e um teste novo valida os exemplos novos e rejeita `ModeloCriacao` com `versao`.
- [x] 2.2 Na query, ajustar apenas os textos: descrição de `Situacao` no `openapi.yaml`, comentário de `Situacao.java` e `bruno/modelos/02-listar-ativos.bru`. Prova: `mvn -q test` da query verde.

## 3. Domínio (TDD: teste falhando primeiro)

- [x] 3.1 Regra do nome copiado (P5, design D4): `NomeCopia.de(nomeOrigem, versaoNova)` trunca para caber em 100 caracteres. Prova: testes de unidade com nome curto, nome de 100 caracteres e versão de 3 dígitos.
- [x] 3.2 Pré-condições de publicação no domínio (`Modelo.publicar(templateEstrutural, templateVariavel)`): acumula as violações de estrutural ausente, variável ausente e sem indexador 1; rejeita modelo não `RASCUNHO`. Prova: testes de unidade com cada violação isolada, as três juntas e o modelo `ATIVO`.
- [x] 3.3 Próxima versão: `Versao.proxima(maxAtual)` com teto de 999. Prova: testes de unidade (vazio → 1, 3 → 4, 999 → exceção de domínio que vira 422).

## 4. Aplicação e persistência

- [x] 4.1 Porta `Modelos` com criação serializada por `idModelo` (advisory lock, design D2) e `max(versao)`. Prova: teste de integração (Testcontainers) com duas threads clonando `COMPPIX` ao mesmo tempo, que resultam nas versões 4 e 5; teste que segura o advisory lock numa sessão externa por mais de 2 s e recebe 503.
- [x] 4.2 `CriarModelo` sem `versao`: v1 para `idModelo` novo e 409 para existente (P2, design D5). Prova: testes de API (`COMPDOC` → v1; `COMPPIX` → 409 com `detail` do clone; corpo com `versao` → 400).
- [x] 4.3 `ClonarModelo` (design D4): templates copiados com `INSERT … SELECT`, modelo `RASCUNHO`, idempotência com a rota contendo o path. Prova: testes de API para os cenários "Clonar versão ativa" (as associações do v4 iguais às do v2, por consulta direta, e o `ETag` dos templates do v2 inalterado), nome copiado, rascunho sem variável, descrição informada, edição da descrição depois do clone (`PATCH` com o `ETag` do clone; origem inalterada), origem inexistente, retry com a mesma chave e versões esgotadas. Teste de atomicidade: falha injetada na cópia das associações variáveis não deixa template nem modelo novo.
- [x] 4.4 `PublicarModelo` (design D3), com o replay de idempotência antes da checagem de `ETag`. Prova: testes de API para publicar com outra versão ativa (v2 e v4 `ATIVO`), pré-condições (`COMPBOL` v2 → 422 com `templateEstrutural.posicaoIndexador`; rascunho sem templates → dois erros), já publicado → 409, template compartilhado já `PUBLICADO` (`ETag` inalterado), sem `If-Match` → 428, `ETag` velho → 412, retry após sucesso com a mesma chave → 200 igual.
- [x] 4.5 Concorrência publicação × edição pela aplicação. Prova: teste de integração com duas threads (`PUT …/campos` no estrutural e publicação do mesmo rascunho), repetido N vezes: nunca o modelo `ATIVO` com um template cuja última edição a validação não viu; o perdedor recebe 409 ou 412.
- [x] 4.6 `PATCH /templates-variaveis/{id}` (design D6). Prova: testes de API para renomear rascunho, template `PUBLICADO` → 409, sem `If-Match` → 428 e `ETag` velho → 412.

## 5. Web, erros e contrato

- [x] 5.1 Controllers das rotas novas e mapeamento dos erros de D7 no `ApiExceptionHandler`. Prova: todas as respostas dos testes de API das seções 4.2 a 4.6 validam contra o `openapi.yaml` (teste de contrato estendido). Prova negativa: remover temporariamente um item de `errors[]` faz um teste falhar (depois revertido).
- [x] 5.2 Garantias estáticas mantidas (sem springdoc, Spring Security nem `@CrossOrigin`). Prova: `GarantiasEstaticasTest` verde.

## 6. Documentação e ponta a ponta

- [x] 6.1 Atualizar o `README.md` do contrato (tabela de operações e política), o `README.md` da aplicação e a coleção Bruno: remover `versao` dos `POST /modelos`, reescrever `07-criar-modelo-existente` e acrescentar o fluxo clonar → renomear template → publicar. Prova: execução da coleção com banco, query e command de pé, todas as requisições verdes e saída lida. Sem o CLI do Bruno, `curl` com a saída registrada.
- [x] 6.2 Atualizar `IMPLEMENTACAO_SUMARIO.md`.
- [x] 6.3 `mvn -q verify` na command e na query. Prova: as duas verdes, saída lida, sem `-DskipTests`.

## 7. Auditoria

- [x] 7.1 Auditoria do `java-revisor` (modo `auditoria`) sobre `apps/gestao-comprovantescommand` e a `v1.0.09`, com veredicto APROVADO. Prova: relatório do agent; pendências corrigidas e a auditoria repetida até APROVADO.
