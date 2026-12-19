## 1. Decisões pendentes (nível Ajusta, resolver antes do primeiro commit)

- [x] 1.1 Confirmar com o PO as questões em aberto Q1 (formato na fio por `tipoDado` nas respostas — recomendação do design: DECIMAL → string, DATA → `yyyy-mm-dd`, DATA_HORA → ISO 8601 com offset, BOOLEANO → booleano, UUID → string) e Q2 (limite por campo TEXTO — recomendação: só o limite global de 64 KB), e registrar a decisão no `design.md`. Prova: `design.md` com as duas decisões registradas; nenhum número ou regra inventada sem resposta do PO.

## 2. Banco

- [x] 2.1 Escrever `infra/local/postgres/migrations/v1.0.10.-schema-comprovantes.sql` (design D1, D3, D4, D6, D10): numa transação, criar o schema `comprovantes` e a tabela `comprovante` com `id_comprovante` (`uuid` padrão `uuidv7()`), FK `(id_modelo, versao)` para `catalogo.modelo`, `valores` `jsonb` (D2), `indexadores` `jsonb` com posição como chave e valor em texto (D3), `data_hora_emissao` `timestamptz` padrão `now()` e CHECKs de que ambos os JSONs são objetos; índices GIN `jsonb_path_ops` em `indexadores` e btree `(data_hora_emissao DESC, id_comprovante DESC)`; `GRANT INSERT` em `comprovantes.comprovante` para `catalogo_escrita` e `GRANT SELECT` para `catalogo_leitura`; sem `UPDATE` nem `DELETE` (D4). Comentários em português. Prova: subir o banco com volume vazio (`docker compose -f infra/local/postgres/postgres-db-v18.yml up`) e ler o log sem erro; `\d+ comprovantes.comprovante` mostra FK, CHECKs e os dois índices; `\dp comprovantes.comprovante` mostra só `INSERT` na escrita e só `SELECT` na leitura.
- [x] 2.2 Atualizar `verificar-catalogo.sql` com as novas invariantes (D6): escrita sem `UPDATE`/`DELETE` em comprovante (privilégio insuficiente); leitura sem `INSERT`; FK `(id_modelo, versao)` rejeitando par inexistente; `indexadores` e `valores` não-objeto rejeitados pelo CHECK. Prova: o script roda contra o banco novo com todos os cenários OK e saída 0. Prova negativa: conceder `UPDATE` da escrita à mão faz a checagem correspondente falhar com saída ≠ 0 (depois revertida).
- [x] 2.3 Revisar os textos do banco e da documentação de apoio (`infra/local/postgres/README.md`, `explicacao.md`, `exemplos-queries.sql` e `docs/documenta-catalogo`) para o schema `comprovantes` e para a decisão de guardar comprovantes em JSONB no Postgres (D1), sem prometer NoSQL físico nesta fatia. Prova: `grep -rn -i "comprovantes do NoSQL\|nosso NoSQL"` em `infra` e `docs` só devolve ocorrências históricas explicitamente marcadas como superadas.

## 3. Contrato

- [x] 3.1 Atualizar `docs/contratos-rest/gestao-comprovantescommand/openapi.yaml` (design D7): `POST /comprovantes` com `Idempotency-Key` obrigatória e corpo `ComprovanteEmissao` (`idModelo`, `versao`, `valores`); resposta 201 com `Location` e corpo `ComprovanteEmitido` (`idComprovante`, `idModelo`, `versao`, `valores`, `indexadores`, `dataHoraEmissao`); 400/404/409/413/415/422/503; entrada estrita. Prova: o `ContratoOpenApiTest` existente continua verde (`mvn -q test -Dtest=ContratoOpenApiTest`) e um teste novo valida os exemplos dos schemas novos e rejeita `ComprovanteEmissao` com propriedade desconhecida.
- [x] 3.2 Atualizar `docs/contratos-rest/gestao-comprovantesquery/openapi.yaml`: `GET /comprovantes` com os parâmetros `indexador1`–`indexador5`, `page` e `size`; schemas `PaginaComprovantes` e `ComprovanteResumo` (D10). Prova: o teste de contrato existente continua verde e um teste novo valida um exemplo de cada schema novo.

## 4. Command — domínio (TDD: teste falhando primeiro)

- [x] 4.1 Desnormalização de indexadores (D3): a partir da composição do modelo e dos valores aceitos, montar `indexadores` com a posição como chave e o valor na forma de texto. Prova: testes de unidade para modelo com indexadores nas posições 1 e 3 (apenas essas chaves), valor INTEIRO convertido para texto e cada tipo de dado na forma acordada na 1.1.
- [x] 4.2 Validação de `valores` contra a composição do modelo, acumulando erros no padrão `Validacao` existente: campo desconhecido, obrigatório ausente (`aceitaNuloVazio = false`), tipo incompatível com `tipoDado` e indexador vazio/em branco. Prova: testes de unidade com cada violação isolada e as várias juntas em `errors[]`.
- [x] 4.3 Pré-condições do modelo: par `(idModelo, versao)` inexistente → 404; situação diferente de `ATIVO` (inclusive versão retirada com outra vigente) → 409. Prova: testes de unidade com a porta simulada.

## 5. Command — aplicação e persistência

- [x] 5.1 Porta `Comprovantes` e caso de uso `EmitirComprovante` com idempotência reaproveitando `chave_idempotencia` na rota `POST /comprovantes`, com INSERT e registro de idempotência na mesma transação (D5, D8). Prova: testes de API para os cenários da spec `emissao-comprovantes` — replay com mesma chave e corpo reproduz 201/`Location`/corpo e grava um único comprovante; corpo diferente → 422; chave ausente → 400 com `errors[].parametro = Idempotency-Key`. Teste de atomicidade: falha injetada no registro de idempotência não deixa comprovante sem registro.
- [x] 5.2 Adaptador de persistência (JDBC, Testcontainers com o seed real): INSERT da linha em `comprovantes.comprovante` com `valores` e `indexadores`, validação da composição e INSERT na mesma conexão (D8). Prova: teste de integração lendo a linha persistida (posições e formas de texto conforme D3) e um teste que confirma que a FK barra INSERT direto com `(id_modelo, versao)` inexistente.

## 6. Query — aplicação e persistência

- [x] 6.1 Porta `Comprovantes` e caso de uso `ListarComprovantes`: filtros opcionais `indexador1`–`indexador5` combinados por E (ausência não restringe), paginação por offset e ordem fixa `dataHoraEmissao` DESC com desempate `idComprovante` DESC (D10). Prova: testes de unidade com a porta simulada (filtros repassados; ausência não restringe; limites de `page`/`size`).
- [x] 6.2 Adaptador JDBC com contenção `indexadores @> '{"<posição>": "<valor>"}'` usando o GIN (D3), `count(*)` e a listagem na mesma transação `readOnly`, e o índice btree da ordem fixa. Prova: teste de integração (Testcontainers, seed real, comprovantes emitidos na própria preparação) para sem filtro, filtro único, filtros combinados, filtro sem correspondência (`items` vazio e `totalElements` 0), página além da última e ordem com empate (desempate por `idComprovante` desc); `EXPLAIN` da consulta com filtro usando o GIN e da listagem sem filtro usando o btree (saída lida).

## 7. API REST (as duas aplicações)

- [x] 7.1 Controller `POST /comprovantes` na command e mapeamento dos erros no `ApiExceptionHandler` (404/409/400 agregado/413). Prova: todos os cenários da spec `emissao-comprovantes` em testes de API, e as respostas validam contra o `openapi.yaml` (teste de contrato estendido). Prova negativa: renomear temporariamente um campo do mapeamento faz o teste falhar (depois revertido).
- [x] 7.2 Controller `GET /comprovantes` na query, com conversão snake_case → camelCase e validação de `size` fora de 1–100 antes do banco. Prova: todos os cenários da spec `consulta-comprovantes` em testes de API, incluindo `size` 0 e 101 → 400 e validação contra o `openapi.yaml`.
- [x] 7.3 Garantias estáticas mantidas nas duas aplicações (sem springdoc, Spring Security nem `@CrossOrigin`). Prova: `GarantiasEstaticasTest` verde nas duas.
- [x] 7.4 Comportamento sob falha nas rotas novas: banco parado responde 503 com `Retry-After` e erro inesperado responde 500 sem vazamento. Prova: os testes existentes de banco fora do ar e de erro inesperado parametrizados para incluir `POST /comprovantes` e `GET /comprovantes`.

## 8. Documentação e ponta a ponta

- [x] 8.1 Atualizar os `README.md` dos dois contratos (tabela de operações), os `README.md` das duas aplicações e as coleções Bruno: fluxo de emissão (emitir com chave, replay, erro de validação) e consulta com filtros. Prova: execução das coleções com banco, query e command de pé, todas as requisições verdes e saída lida. Sem o CLI do Bruno, as mesmas chamadas via `curl`, com a saída registrada.
- [x] 8.2 Atualizar `IMPLEMENTACAO_SUMARIO.md`.
- [x] 8.3 `mvn -q verify` na command e na query. Prova: as duas verdes, saída lida, sem `-DskipTests`.

## 9. Auditoria

- [x] 9.1 Auditoria do `java-revisor` (modo `auditoria`) sobre `apps/gestao-comprovantescommand`, `apps/gestao-comprovantesquery` e a `v1.0.10`, com veredicto APROVADO. Prova: relatório do agent; pendências corrigidas e a auditoria repetida até APROVADO.