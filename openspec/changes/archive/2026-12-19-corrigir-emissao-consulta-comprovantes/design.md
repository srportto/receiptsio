## Context

Correção da change `emissao-consulta-comprovantes`. Os defeitos e as entradas que os reproduzem estão na tabela da `proposal.md`. As causas no código:

| Causa | Onde |
|---|---|
| `compativel()` só confere `valor instanceof String` para DECIMAL, DATA, DATA_HORA e UUID, e aceita `BigInteger` sem limite para INTEIRO | `ComposicaoModelo` (command) |
| Vazio/em branco só é recusado quando o campo é indexador | `ComposicaoModelo.aceitar` |
| `LinkedHashMap` por nome: no estrutural, `put` sobrescreve; no variável, `putIfAbsent` descarta | `ComposicaoModelo.de` |
| `converter()` chama `longValue()`, que no Jackson 3 lança exceção fora de 64 bits | `ComprovantesJdbc` (query) |
| A mensagem do pgjdbc inclui `Detail` e `Where` do servidor, com trechos do JSON | URL dos dois datasources |

```
 POST numero_lote=2^63 ──▶ command ──201──▶ comprovante (imutável)
                                                  │
 GET /comprovantes ──▶ query ──▶ longValue() ──✗ 500 em toda página que contém a linha
```

Restrições herdadas: regra de negócio na aplicação, não em trigger; contrato como fonte da verdade; comprovante imutável também por privilégio; comentários em português.

## Goals / Non-Goals

**Goals:**

- Tudo que a emissão aceita respeita o `tipoDado` e volta igual na consulta;
- nenhuma linha gravada derruba a listagem;
- os defeitos da tabela viram testes que falham antes da correção.

**Non-Goals:**

- mudar o formato de `valores` ou de `indexadores`, ou criar migration;
- canonicalizar indexadores: continua valendo a igualdade exata de texto (D3 da change original);
- apagar ou corrigir comprovantes já gravados: exigiria superusuário e decisão do dono do produto;
- `GET /comprovantes/{id}`.

## Decisions

### D1 — Formato conferido no domínio, por `tipoDado`

Uma regra de domínio sem framework, com `switch` exaustivo sobre `TipoDado` (tipo novo não compila sem regra), usada por `ComposicaoModelo`. O valor é validado, não convertido: `valores` continua gravado como veio.

| `tipoDado` | Aceita |
|---|---|
| `TEXTO` | texto |
| `INTEIRO` | inteiro JSON entre −(2^53 − 1) e 2^53 − 1 (Q1) |
| `DECIMAL` | `^-?(0\|[1-9][0-9]*)(\.[0-9]+)?$`: ponto decimal, sem expoente, sinal `+`, separador de milhar nem zero à esquerda |
| `DATA` | `aaaa-mm-dd`, data existente no calendário |
| `DATA_HORA` | `aaaa-mm-ddThh:mm:ss[.fração](Z\|±hh:mm)`, instante válido (RFC 3339, o `date-time` do OpenAPI) |
| `BOOLEANO` | booleano JSON |
| `UUID` | forma canônica 8-4-4-4-12, maiúsculas ou minúsculas |

`DATA` e `DATA_HORA` combinam expressão regular e `java.time`: só o `java.time` aceitaria hora sem segundos e anos com mais de quatro dígitos. No `UUID`, `UUID.fromString` sozinho aceitaria `1-1-1-1-1`; a query já usa a mesma expressão para `idTemplate`.

**Alternativas:** *validar com CHECK no JSONB* — o banco não conhece a composição, e a diretriz é regra na aplicação. *Validar no `openapi.yaml`* — o schema também não conhece o tipo de cada campo.

### D2 — Vazio conta como ausente só em campo obrigatório

Texto vazio ou em branco em campo com `aceitaNuloVazio = false` responde 400 (`é obrigatório`), qualquer que seja o tipo. O indexador mantém a mensagem própria. Em campo opcional, `""` é aceito só para `TEXTO`; nos demais tipos é formato inválido, e a ausência se expressa com `null` ou omitindo o campo (Q2).

### D3 — Texto que o PostgreSQL não guarda com fidelidade é recusado

U+0000 (o `jsonb` recusa) e surrogate sem par (vira `?` na conversão para UTF-8) respondem 400 apontando `valores.<campo>`. Outros caracteres de controle, como quebra de linha, continuam válidos: são texto legítimo.

Na query, `indexadorN` recusa só NUL, pelo mesmo motivo. Não se reaproveita a regra do filtro `nome`, que recusa todo caractere de controle: ela impediria encontrar um valor com quebra de linha que a emissão aceitou.

### D4 — Leitura total, sem conversão manual

A query troca o `converter()` pela desserialização genérica do Jackson (`Map<String, Object>`), que cobre todo JSON: `Integer`, `Long` ou `BigInteger` conforme o tamanho. Remove código e elimina a classe inteira de falha, inclusive para linhas gravadas antes desta correção.

**Alternativa:** *só limitar na emissão* — deixaria a consulta refém de qualquer linha antiga ou carregada por fora. As duas defesas são necessárias.

### D5 — Nome ambíguo: 422 na publicação, 409 na emissão

Ambiguidade é haver, na união dos dois templates, dois `idCampo` **diferentes** com o mesmo `nomeCampo`, sem diferenciar maiúsculas de minúsculas (a mesma comparação da unicidade do catálogo). O **mesmo** campo nos dois templates continua permitido, com o estrutural governando (caso de `data_hora_transacao` no COMPPIX v2).

- **Publicação:** mais uma pré-condição, reunida às outras em `errors[]`, com `parametro = templates.nomeCampo` e os nomes na mensagem. É o ponto certo: depois de publicada, a composição não muda mais.
- **Emissão:** `ComposicaoModelo` recusa a composição ambígua e a API responde 409. Só alcança modelos publicados antes desta correção; a saída é clonar e publicar sem a ambiguidade.

**Alternativas:** *proibir nome repetido no catálogo* — contraria `catalogo-modelos-comprovante`, que aceita o mesmo nome com tipos diferentes; nomes iguais em modelos distintos não causam problema. *Chavear `valores` por `idCampo`* — quebra o contrato e foi rejeitada no D2 original. *Recusar ao associar campos* — a ambiguidade pode surgir só da combinação dos dois templates, conhecida no modelo.

### D6 — Detalhe do servidor fora das mensagens do driver

`logServerErrorDetail=false` na URL dos dois datasources. Verificado na exploração: com a opção, a mesma falha registra só `ERROR: unsupported Unicode escape sequence`, sem o trecho do JSON. SQLSTATE e nome da constraint permanecem, o que basta para o diagnóstico e para a tradução de erros.

**Alternativa:** *filtrar no logger* — depende de reconhecer dado pessoal no texto e não cobre a pilha de exceção.

### D7 — Entrada estrita completa na consulta

Parâmetro repetido em `GET /comprovantes` responde 400 (`não pode ser repetido`), acumulado com os demais erros. Hoje o Spring junta os valores com vírgula e a busca devolve vazio, o que o cliente lê como "não existe". Codificação inválida na query string vira 400 no tratador central; a correção alcança todas as rotas da query, porque a falha ocorre na leitura dos parâmetros pelo container.

### D8 — Idempotência e limites

`CorpoCanonico` não muda, então as chaves gravadas antes da correção seguem válidas e o replay devolve a resposta original. A validação roda depois da reserva, na mesma transação, e um 400 desfaz a reserva: o cliente corrige o corpo e reutiliza a chave. Nenhuma dependência, fila, pool ou prazo muda; a validação é linear num corpo já limitado a 64 KB.

Os `indexadores` da resposta passam a sair em ordem de posição: `Map.copyOf` não garante ordem (a exploração devolveu `{"2":…,"1":…}`).

### D9 — Change nova, depois do archive da original

As correções mudam requisitos que só entram em `openspec/specs/` com o archive de `emissao-consulta-comprovantes`. Ordem: corrigir os textos errados do design dela, arquivá-la e então aplicar esta. Segue o precedente de `corrigir-catalogo-modelos-comprovante`.

**Alternativa:** *reabrir a original* — perderia o registro de que a auditoria aprovou um comportamento fora da spec.

## Risks / Trade-offs

- [Cliente que envia valor fora do formato passa a receber 400] → O contrato já descrevia os formatos; não há consumidor além de Bruno e `curl`. Conferir que os exemplos dos contratos, do README e do Bruno passam.
- [Comprovantes inválidos já gravados continuam lá] → A leitura tolerante os lista. O banco local tinha um único comprovante (COMPTED v1) em 2026-12-19.
- [Modelo `ATIVO` ambíguo para de emitir] → Intencional: hoje ele grava comprovante que nenhum filtro encontra. A tarefa 1.3 lista os existentes.
- [`logServerErrorDetail=false` reduz o detalhe no diagnóstico] → SQLSTATE, mensagem e constraint permanecem; o detalhe continua no log do próprio PostgreSQL.
- [Regra de formato duplicada entre command e portal no futuro] → O contrato documenta as expressões; não há tela de emissão nesta fatia.

## Migration Plan

1. Corrigir os textos da change original e arquivá-la.
2. Contratos primeiro, depois a **query** (tolerante a qualquer linha) e então a **command**. Nessa ordem a listagem já está protegida quando a emissão muda.
3. Regerar os tipos do portal.
4. Rollback: voltar a versão das aplicações; não há mudança de esquema nem de dado.

## Open Questions

Nenhuma bloqueia.

- **Q1 (Ajusta — RESOLVIDA em 2026-12-19, decisão do dono do produto):** faixa do `INTEIRO` de ±(2^53 − 1): acima disso o JavaScript do portal arredonda o número em silêncio, e identificador longo cabe em `TEXTO`. Alternativa descartada: 64 bits.
- **Q2 (Ajusta — RESOLVIDA em 2026-12-19, decisão do dono do produto):** `""` em campo opcional que não é `TEXTO` é recusado. Alternativa descartada: tratar como `null`.
- **Q3 (Registra):** canonicalização dos indexadores. Gatilho: usuário não encontrar comprovante por diferença de grafia (`10.5`/`10.50`, caixa do UUID).
- **Q4 (Registra):** `GET /comprovantes/{id}`. O `Location` do 201 aponta para uma rota inexistente; até ela existir, o contrato diz isso.
