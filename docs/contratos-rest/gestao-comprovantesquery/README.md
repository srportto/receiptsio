# Contrato REST: gestao-comprovantesquery

API somente leitura do catálogo de modelos de comprovante, para a tela web de administração.

- `openapi.yaml`: contrato OpenAPI 3.1, **fonte da verdade**. A aplicação não leva anotações OpenAPI.
- `bruno/`: coleção do [Bruno](https://www.usebruno.com/). Abra a pasta `bruno/` (Open Collection) e escolha o
  ambiente `local` (`baseUrl` = `http://localhost:9080`). Os dados esperados são os do seed de `infra/local/postgres`.
  A pasta `comprovantes/` exercita a listagem de comprovantes (o seed não emite comprovantes, então a listagem e o
  filtro podem voltar vazios sem falhar; para ter itens, emita pela coleção `gestao-comprovantescommand`). Inclui
  os 400 de parâmetro repetido (05) e de NUL em `indexador2` (06).

| Operação | Rota | Observação |
|---|---|---|
| Listar | `GET /modelos` | filtros opcionais `situacao`, `idModelo`, `versao`; paginação `page` (a partir de 1) e `size` (padrão 20, máx. 100) |
| Detalhar | `GET /modelos/{idModelo}/versoes/{versao}` | modelo + templates estrutural e variável, cada um com `situacao` (`RASCUNHO`/`PUBLICADO`) e campos; o template é `null` em modelo `RASCUNHO` que ainda não o tem |
| Listar campos | `GET /campos` | filtros opcionais `nome` (trecho, sem distinguir maiúsculas; vazio = 400) e `tipoDado`; `page` e `size` (padrão 20, máx. 100) |
| Listar templates estruturais | `GET /templates-estruturais` | filtros opcionais `situacao` (`RASCUNHO`/`PUBLICADO`) e `nome`; itens com `quantidadeCampos`, `quantidadeModelosQueUsam` (modelos de qualquer situação que o referenciam) e `possuiIndexador1` (nulo nos variáveis); inclui templates órfãos |
| Listar templates variáveis | `GET /templates-variaveis` | mesmos filtros e regras de `GET /templates-estruturais` |
| Detalhar template estrutural | `GET /templates-estruturais/{idTemplate}` | campos em `ordem`, `modelosQueUsam` (até 200, `modelosQueUsamTruncado`); 404 se não existir ou for de outro tipo; sem `ETag` |
| Detalhar template variável | `GET /templates-variaveis/{idTemplate}` | mesmas regras do detalhe estrutural, sem `posicaoIndexador` nos campos |
| Listar comprovantes | `GET /comprovantes` | filtros opcionais `indexador1`–`indexador5` (igualdade estrita de texto por posição; presente e vazio = 400; NUL `%00` = 400; parâmetro repetido = 400; codificação inválida = 400); `page` (a partir de 1) e `size` (padrão 20, máx. 100); itens autossuficientes (`valores` completos + `indexadores`); ordem fixa `dataHoraEmissao` DESC, desempate `idComprovante` DESC |

Resposta de listagem: `{ items: [...], pagination: { page, size, totalElements, totalPages } }`.
Erros: `application/problem+json` (RFC 9457): 400, 404, 500, 503.

Exemplos (com a aplicação de pé em `localhost:9080`):

```bash
curl -s "localhost:9080/campos?nome=pix"
curl -s "localhost:9080/templates-estruturais?situacao=RASCUNHO"
curl -s "localhost:9080/templates-estruturais/<idTemplate>"
curl -s "localhost:9080/comprovantes?indexador1=<valor-do-indexador-1>"
curl -s -w '\nHTTP %{http_code}\n' "localhost:9080/campos?tipoDado=MOEDA"    # 400
```

**Mudança incompatível (v1.0.08 / change `gestao-comprovantescommand`):** `templateEstrutural` e `templateVariavel`
passaram a aceitar `null` e ganharam `situacao`. Consumidores devem tratar template ausente.
