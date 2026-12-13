## Why

O portal de gestão do catálogo (`gestao-comprovantesweb`) precisa fechar o ciclo de vida de um modelo:
**clonar** uma versão para começar a próxima, **editar** o rascunho e **publicar**. Hoje a
`gestao-comprovantescommand` monta rascunhos, mas não publica, não clona e não renomeia template variável. Além
disso, o `POST /modelos` exige que o cliente escolha a `versao`. O dono do produto decidiu (exploração de
2026-11-28) que:

- clonar **copia** os templates;
- publicar **não** inativa a versão vigente, e um modelo **pode ter várias versões ATIVO**;
- uma versão nova nasce como rascunho do mesmo modelo, por clone, e depois pode ter descrição e nomes editados;
- a versão é **definida pelo backend**: a anterior mais um.

## What Changes

- **Publicar:** `POST /modelos/{idModelo}/versoes/{versao}/publicacao` (`If-Match` e `Idempotency-Key`). Faz
  `RASCUNHO → ATIVO` e, na mesma transação e antes do modelo, marca como `PUBLICADO` os templates ainda em
  rascunho. Pré-condições (os dois templates e o indexador na posição 1) violadas respondem 422 com todas as
  violações em `errors[]`. Não mexe nas outras versões.
- **Clonar:** `POST /modelos/{idModelo}/versoes/{versao}/clones` (`Idempotency-Key`). Cria o rascunho
  `(idModelo, max(versao) + 1)` com **cópias** dos dois templates (novos ids, `RASCUNHO`, mesmas associações). Os
  campos não são copiados: o catálogo de campos é global. A origem pode estar em qualquer situação.
- **Versão calculada pelo backend**, serializada por `idModelo`. Passar de 999 responde 422.
- **BREAKING** `POST /modelos`: `versao` sai do corpo. Um `idModelo` novo nasce na versão 1. Um `idModelo` que já
  existe responde 409 e indica o clone (premissa P2).
- `PATCH /templates-variaveis/{idTemplate}`: renomear e alterar a descrição do template variável em rascunho, por
  simetria com o estrutural. Necessário para editar o nome depois do clone.
- **BREAKING (regra de dados)** Várias versões `ATIVO` por `idModelo`: a migration `v1.0.09` remove o índice
  `uk_modelo_ativo` e concede à `catalogo_escrita` `UPDATE (situacao)` nos templates.
- Contrato `docs/contratos-rest/gestao-comprovantescommand/openapi.yaml`, `README.md` e coleção Bruno
  atualizados. Na query, só os textos que dizem "vigente" ou "no máximo uma ativa".
- Verificador `infra/local/postgres/verificar-catalogo.sql`, `exemplos-queries.sql`, `explicacao.md` e `README.md`
  do banco revisados para a regra nova.

## Premissas

Confirmadas pelo dono do produto em 2026-12-13, como estão abaixo. Em P5, ele acrescentou: depois do clone, a pessoa
MUST poder editar a descrição do modelo (do comprovante) no rascunho novo, pelo `PATCH /modelos/{idModelo}/versoes/{versao}`.

| # | Premissa confirmada | Alternativa descartada |
|---|---|---|
| P1 | Quem emite um comprovante informa sempre `(idModelo, versao)`. `ATIVO` significa "pode ser usada", e deixa de existir "a versão vigente" (o catálogo não resolve mais uma única ATIVO, e o ponteiro `modelo:{id}:vigente` do cache planejado sai do desenho). | A vigente passa a ser a maior versão `ATIVO`. |
| P2 | `POST /modelos` só cria `idModelo` novo (v1). Para um `idModelo` existente responde 409 e aponta o clone. | Criar uma versão vazia `max + 1`. |
| P3 | Inativar e reativar avulsos ficam **fora** desta change. Sem eles, nenhuma versão vira `INATIVO` pela aplicação. | Incluir `POST …/inativacao` e `POST …/reativacao` (o trigger já permite). |
| P4 | Clone só para o **mesmo** `idModelo`. | `idModeloDestino` opcional, começando na v1. |
| P5 | Nome dos templates copiados: o nome da origem com o sufixo ` (cópia v<N>)`, com a origem truncada para caber em 100 caracteres. A descrição é copiada (ou vem do corpo do clone) e pode ser editada depois no rascunho. | Nome padrão `Estrutura <idModelo> v<N>` / `Variáveis <idModelo> v<N>`. |

## Critérios observáveis (DoR)

- Clonar `COMPPIX` v2 gera `COMPPIX` v4 `RASCUNHO` (v3 já existe), com dois templates novos `RASCUNHO` e as mesmas
  associações do v2. Os templates do v2 continuam `PUBLICADO` e intactos.
- Publicar `COMPPIX` v4 a deixa `ATIVO` com a v2 também `ATIVO`, e os templates da v4 ficam `PUBLICADO`.
- Publicar `COMPBOL` v2 (sem indexador 1) responde 422 com `errors[]` apontando o indexador, e nada muda.
- Dois clones simultâneos de `COMPPIX` geram as versões 4 e 5, sem 409 nem 503 com o banco saudável.
- Repetir clone ou publicação com a mesma `Idempotency-Key` devolve a resposta original, sem criar outra versão.

Limites: herdam os da command (corpo de 64 KB, pool de 5, `statement_timeout` 5 s, `lock_timeout` 2 s, 503 com
`Retry-After` e sem retry interno). Um clone copia no máximo 400 associações (2 × 200) numa transação.

## Fora de escopo

Inativar e reativar (P3), excluir modelo, template ou campo, alterar campo, clone para outro `idModelo` (P4),
clonar template avulso, autenticação, autorização e CORS, carga de cache e emissão de comprovantes.

## Capabilities

### New Capabilities
<!-- nenhuma -->

### Modified Capabilities
- `edicao-catalogo-modelos`: publicar, clonar, versão calculada pelo backend no `POST /modelos`, `PATCH` do
  template variável, idempotência e concorrência estendidas às rotas novas. Sai o requisito "Nenhuma rota publica".
- `catalogo-modelos-comprovante`: várias versões `ATIVO` por `id_modelo`. Sai a consulta "versão vigente".
- `postgres-local`: a role de escrita ganha `UPDATE (situacao)` nos templates, e o seed deixa de afirmar uma única
  ativa como invariante.

## Impact

- `apps/gestao-comprovantescommand`: casos de uso `PublicarModelo`, `ClonarModelo` e `AlterarTemplateVariavel`;
  `CriarModelo` sem `versao`; portas e adaptadores JPA; controllers; testes.
- `infra/local/postgres/migrations/v1.0.09.-varias-versoes-ativas-e-publicacao.sql` (nova), o verificador e a
  documentação do banco.
- `docs/contratos-rest/gestao-comprovantescommand/` (contrato, README, Bruno). Na query, só textos.
- Consumidor: `gestao-comprovantesweb`. A coleção Bruno é o único cliente atual afetado pela quebra do `POST /modelos`.
