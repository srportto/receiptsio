Cada correção começa pelo teste que reproduz o defeito e falha (RED) com a entrada da tabela da `proposal.md`. Comandos Maven rodam na pasta da aplicação; `-DskipTests` não é prova.

## 1. Preparação

- [x] 1.1 Corrigir o `design.md` de `emissao-consulta-comprovantes`: no D4, `INSERT ... RETURNING` exige `SELECT`, e por isso o adaptador lê `uuidv7()` e `now()` antes; no D2, apontar a ambiguidade de nomes tratada nesta change. Arquivar a change (`/opsx:archive`). Prova: `openspec/specs/emissao-comprovantes/spec.md` e `openspec/specs/consulta-comprovantes/spec.md` existem, e `openspec validate corrigir-emissao-consulta-comprovantes --strict` passa.
- [x] 1.2 Confirmar com o dono do produto Q1 (faixa do `INTEIRO`) e Q2 (`""` em campo opcional que não é `TEXTO`) e registrar no `design.md`. Se a resposta diferir da recomendação, ajustar a spec antes de codificar. Prova: as duas decisões registradas com data.
- [x] 1.3 Listar no banco local, só com `SELECT`, os modelos `ATIVO` com nomes ambíguos (D5). Prova: consulta e saída registradas; se houver algum, avisar o dono do produto antes do grupo 5.

## 2. Contratos (design D1, D5, D7)

- [x] 2.1 `gestao-comprovantescommand/openapi.yaml`: formato por `tipoDado` e faixa do `INTEIRO` em `ValoresComprovante`; exemplos de 400 (formato e faixa) e de 409 (nomes ambíguos) em `POST /comprovantes`; exemplo de 422 com `templates.nomeCampo` na publicação; trocar a afirmação de que o detalhe do comprovante pertence à query por "ainda não há rota de detalhe". Prova: `mvn -q test -Dtest=ContratoOpenApiTest,ExemplosContratoTest` verde, com teste novo validando os exemplos.
- [x] 2.2 `gestao-comprovantesquery/openapi.yaml`: NUL, parâmetro repetido e codificação inválida no 400 de `GET /comprovantes`; a mensagem de exemplo de `size` passa a ser a real ("deve ser um inteiro de 1 a 100"), também no `ContratoOpenApiTest`. Prova: mesmo comando, na query, verde.

## 3. Query: leitura tolerante e filtros estritos (design D3, D4, D7)

- [x] 3.1 `ComprovantesJdbc`: substituir `converter()` pela desserialização genérica do Jackson. Prova: teste novo em `ComprovantesJdbcTest` e em `ComprovantesApiTest` com uma linha inserida pelo administrador com `numero_lote = 9223372036854775808` (RED: 500) devolve 200 com o número exato; os testes de forma dos valores continuam verdes.
- [x] 3.2 `Validacao` e `ComprovantesController`: recusar NUL em `indexadorN` e parâmetro repetido, acumulando com os demais erros. Prova: testes em `ListarComprovantesTest` e `ComprovantesApiTest` para `indexador2=%00` (RED: 500), `indexador2=a&indexador2=b` (RED: 200 vazio), repetido junto com `size=101` (dois erros) e filtro com quebra de linha, que continua aceito.
- [x] 3.3 `ApiExceptionHandler`: codificação inválida de parâmetro responde 400. Prova: teste de API com `%ED%A0%80` em `/comprovantes` e em `/campos?nome=` (RED: 500 nas duas).

## 4. Command: validação dos valores (design D1, D2, D3, D8)

- [x] 4.1 Regra de formato por `tipoDado` no domínio, com `switch` exaustivo, usada por `ComposicaoModelo`. Prova: teste parametrizado por tipo com os valores aceitos e recusados da spec, inclusive os limites (`±9007199254740991`, `2028-02-29`, `2026-02-30`, fuso ausente, hora sem segundos, `1-1-1-1-1`) (RED nos recusados).
- [x] 4.2 Obrigatório vazio ou em branco, `""` em opcional por tipo, U+0000 e surrogate sem par. Prova: testes em `ComposicaoModeloTest` para cada caso (RED) e para TEXTO com quebra de linha, que continua aceito.
- [x] 4.3 `indexadores` em ordem de posição em `Comprovante` e `NovoComprovante`. Prova: teste de unidade conferindo a ordem das chaves com os cinco indexadores declarados fora de ordem.
- [x] 4.4 Prova pela API em `ComprovantesApiTest`: cada entrada dos itens 1, 2, 4, 5 e 6 da tabela responde 400 com o `parametro` certo, valida contra `ProblemDetails`, não grava comprovante e não consome a chave (a mesma chave com o corpo corrigido responde 201). Incluir o cenário "Limites aceitos".

## 5. Command: nomes ambíguos (design D5)

- [x] 5.1 Regra única de ambiguidade no domínio, sobre a união dos campos dos dois templates. Prova: testes de unidade para tipos diferentes no mesmo template, um em cada template, diferença só de maiúsculas, e o mesmo campo nos dois templates (não é ambíguo).
- [x] 5.2 Publicação: a pré-condição entra em `errors[]` junto das outras (422, `templates.nomeCampo`). Prova: `PublicacaoModeloTest` e `PublicacaoModeloApiTest` com modelo ambíguo (RED: 200) e com ambiguidade mais falta de indexador 1 (dois erros); modelo e templates não mudam.
- [x] 5.3 Emissão: modelo `ATIVO` ambíguo, montado pela conexão de administrador, responde 409 com os nomes (`ConflitoException` nova e título no `ApiExceptionHandler`). Prova: testes em `EmitirComprovanteServiceTest` e `ComprovantesApiTest` (RED: 201 com `indexadores` vazio); COMPPIX v2 continua emitindo.

## 6. Dados fora dos logs (design D6)

- [x] 6.1 `logServerErrorDetail=false` na URL dos datasources das duas aplicações. Prova: na command, teste que força o banco a rejeitar o INSERT com um erro cujo detalhe traz a linha (CHECK temporário criado pelo administrador) e confere que a saída capturada traz a falha e não traz o valor enviado (RED sem a opção). Na query, teste de configuração de que a URL contém a opção. A tradução de SQLSTATE continua verde (`ClassificacaoFalhaBancoTest`).

## 7. Banco

- [x] 7.1 `verificar-catalogo.sql`: `UPDATE` e `DELETE` da escrita sem `WHERE` e privilégios conferidos também por coluna (`has_any_column_privilege`). Na v1.0.10, corrigir o comentário que diz que a aplicação pode informar o instante da emissão. Prova, num banco descartável: saída 0 no banco limpo; saída ≠ 0, com o cenário certo em falha, depois de conceder `UPDATE`, `DELETE` e `UPDATE (valores)`, um de cada vez.
- [x] 7.2 `rollback-v1.0.10.sql`: apagar as chaves de `POST /comprovantes` na mesma transação. Prova, num banco descartável: emitir, aplicar o rollback, reaplicar a v1.0.10 e repetir a requisição com a mesma chave gera um comprovante novo; chaves de outras rotas permanecem.

## 8. Portal, documentação e ponta a ponta

- [x] 8.1 Regerar os tipos do portal (`npm run gerar:api`). Prova: `npm run verificar:api` com saída 0 (hoje sai 1), `npm run typecheck` e `npm test` verdes; `git status` do portal só mostra `src/api/gerado`.
- [x] 8.2 READMEs das duas aplicações e dos contratos e coleções Bruno: formatos por tipo, novos 400/409/422 e casos de erro. Registrar em `IMPLEMENTACAO_SUMARIO.md` os defeitos, a causa de os testes não os terem pego e a correção. Prova: todo exemplo de emissão dos contratos, READMEs e Bruno responde 201 na tarefa 8.3.
- [x] 8.3 Ponta a ponta com as duas APIs e um banco descartável: repetir as 11 linhas da tabela da `proposal.md` e os exemplos da documentação. Prova: saída registrada com o resultado esperado em todas; tudo que respondeu 201 aparece igual em `GET /comprovantes`.
- [x] 8.4 `mvn -q verify` nas duas aplicações. Prova: saída lida, sem teste ignorado.

## 9. Auditoria

- [x] 9.1 Auditoria do `java-revisor` (modo `auditoria`) nas duas aplicações, com a instrução de conferir cada cenário das specs contra um teste que exercite conteúdo inválido, e não só tipo JSON errado. Prova: veredicto APROVADO, com a lista cenário → teste.
