# 🗄️ 03 · Catálogo e modelo de dados

Este documento explica **o que o catálogo guarda, como as peças se encaixam e quais regras são garantidas**, e onde cada regra vive (no banco ou na aplicação).

> 📌 Pré-requisito: leia o [02 · Arquitetura do ecossistema](02-arquitetura-ecossistema.md) para entender as portas e as roles.

---

## 1. 🧩 As peças do modelo

Um **modelo de comprovante** é montado com dois tipos de template, e cada template é uma lista ordenada de **campos**.

```mermaid
erDiagram
    CAMPO ||--o{ TEMPLATE_ESTRUTURAL_CAMPO : "aparece em"
    TEMPLATE_ESTRUTURAL ||--o{ TEMPLATE_ESTRUTURAL_CAMPO : "é composto por"
    CAMPO ||--o{ TEMPLATE_VARIAVEL_CAMPO : "aparece em"
    TEMPLATE_VARIAVEL ||--o{ TEMPLATE_VARIAVEL_CAMPO : "é composto por"
    TEMPLATE_ESTRUTURAL |o--o{ MODELO : "compõe (opcional em rascunho)"
    TEMPLATE_VARIAVEL |o--o{ MODELO : "compõe (opcional em rascunho)"

    CAMPO {
        id_campo PK "identidade automática"
        nome_campo "único por nome sem caixa + tipo"
        tipo_dado "TEXTO, INTEIRO, DECIMAL, DATA, DATA_HORA, BOOLEANO, UUID"
        descricao_base
        data_version "lock otimista"
    }
    TEMPLATE_ESTRUTURAL {
        id_template_estrutural PK "UUIDv7"
        nome_template
        descricao
        situacao "RASCUNHO ou PUBLICADO"
        data_version
    }
    TEMPLATE_ESTRUTURAL_CAMPO {
        ordem "única por template"
        posicao_indexador "1 a 5, ou nulo"
        aceita_nulo_vazio
        descricao_campo_template
    }
    TEMPLATE_VARIAVEL {
        id_template_variavel PK "UUIDv7"
        nome_template
        descricao
        situacao "RASCUNHO ou PUBLICADO"
        data_version
    }
    TEMPLATE_VARIAVEL_CAMPO {
        ordem "única por template"
        aceita_nulo_vazio
        descricao_campo_template
    }
    MODELO {
        id_modelo PK "A-Z 0-9 _ até 10"
        versao PK "1 a 999, atribuída pelo backend"
        descricao
        situacao "RASCUNHO, ATIVO ou INATIVO"
        id_template_estrutural FK "anulável"
        id_template_variavel FK "anulável"
        data_version
    }
```

### 🔑 Duas ideias centrais

| Ideia | Explicação simples |
|---|---|
| 🧱 **Campo é reutilizável** | `valor` existe **uma vez** no dicionário e pode compor o estrutural e o variável de vários modelos. |
| 🧩 **Template é uma lista com regras** | cada template define a **ordem**, quem é **indexador** (só no estrutural) e se o campo **aceita vazio**. A mesma descrição de campo pode ser diferente em cada template. |

---

## 2. 🔢 Identificação: o que é uma versão

```mermaid
flowchart LR
    subgraph MODELO_COMPPIX["🏷️ Código COMPPIX"]
        V1["versão 1<br/>⚪ INATIVO"]
        V2["versão 2<br/>🟢 ATIVO"]
        V3["versão 3<br/>🟡 RASCUNHO"]
    end
    EM["📤 Quem emite comprovante<br/>informa (id_modelo, versao)"]
    EM -->|"COMPPIX v2"| V2
```

| Regra | Valor |
|---|---|
| Chave de um modelo | `(id_modelo, versao)` |
| Código (`id_modelo`) | letras maiúsculas, números e `_`, de 1 a 10 caracteres |
| Versão | inteiro de 1 a 999, **atribuído pelo backend** |
| Versões ativas | **várias** `ATIVO` por código são permitidas |
| "Versão vigente" | **não existe**. Quem emite escolhe `(id_modelo, versao)` |

---

## 3. 🔄 Ciclo de vida: modelo e template

### 3.1 Situação do modelo

```mermaid
stateDiagram-v2
    [*] --> RASCUNHO: criar ou clonar
    RASCUNHO --> ATIVO: publicar (API 🟢)
    ATIVO --> INATIVO: retirar de uso (só o banco 🚧)
    INATIVO --> ATIVO: reativar (só o banco 🚧)

    note right of ATIVO
        Publicado = ATIVO ou INATIVO.
        Chave, descrição e templates congelados.
    end note
    note left of RASCUNHO
        Único estado editável.
        RASCUNHO direto para INATIVO é rejeitado.
    end note
```

> ⚠️ **Publicado não volta a rascunho.** Para mudar um publicado, use **clone**: ele cria uma nova versão em rascunho.
>
> 🚧 **Lacuna conhecida:** o banco aceita `ATIVO ↔ INATIVO`, mas **nenhuma rota da API** faz essa transição hoje. Na prática, a API só publica (`RASCUNHO → ATIVO`) e clona. Se a retirada de uso for necessária, ela precisa de rota própria, com contrato e teste.

**Pré-condições da publicação** (todas são verificadas juntas e a resposta 422 traz a lista em `errors[]`):

1. existe template estrutural vinculado;
2. existe template variável vinculado;
3. o template estrutural tem campo na posição de indexador 1.

### 3.2 Situação do template

```mermaid
stateDiagram-v2
    [*] --> RASCUNHO: criar
    RASCUNHO --> PUBLICADO: publicar um modelo que o usa
    PUBLICADO --> [*]: não muda mais
```

Quando um modelo é publicado, **antes** de ele virar `ATIVO`, os templates vinculados viram `PUBLICADO`. Assim, nenhum comprovante emitido depende de um template que ainda pode mudar.

---

## 4. 📜 Regras de negócio e onde vivem

Cada regra tem uma "casa". Regra na **aplicação** é verificada antes de chegar ao banco; regra no **banco** é a rede de segurança que vale até para quem mexe direto no `psql`.

| # | Regra | Onde é garantida | Erro para quem chama |
|---|---|---|---|
| R1 | `campo` único por `lower(nome_campo)` + `tipo_dado` | 🗄️ banco (unique) | 409 |
| R2 | `tipo_dado` pertence a um domínio fechado | 🗄️ banco (check) | erro de validação |
| R3 | Campo em uso não pode ser excluído | 🗄️ banco (FK `RESTRICT`) | conflito |
| R4 | Campo aparece no máximo uma vez por template | 🗄️ banco (PK) | erro de negócio |
| R5 | Indexador é 1 a 5, único por template, **não aceita nulo** | 🗄️ banco (check + unique) | erro de negócio |
| R6 | `ordem` única por template | 🗄️ banco (unique **deferrable**) | erro de negócio |
| R7 | Publicação exige **indexador na posição 1** | 🗄️ trigger | regra violada (`23514`) |
| R8 | Transição válida: `RASCUNHO → ATIVO`, `ATIVO ↔ INATIVO` | 🗄️ trigger | regra violada (`23514`) |
| R9 | Modelo publicado é imutável (chave, descrição e templates) | 🗄️ trigger | regra violada (`23514`) |
| R10 | Template de modelo publicado é imutável (inclusive associações) | 🗄️ trigger | regra violada (`23514`) |
| R11 | Campo usado por publicado não muda `nome_campo` nem `tipo_dado` | 🗄️ trigger | regra violada (`23514`) |
| R12 | Só rascunho pode ser excluído (a API atual não expõe exclusão) | 🗄️ trigger | regra violada (`23514`) |
| R13 | Modelo publicado exige os dois templates em `ATIVO`/`INATIVO` | 🗄️ check | regra violada |
| R14 | Versão é atribuída pelo backend | 🧠 aplicação | — |
| R15 | `situacao` só muda por publicação e clone (não vem no corpo da requisição) | 🧠 aplicação | erro de validação |
| R16 | Editar exige o `ETag` atual | 🧠 aplicação (`If-Match`) | 428 ou 412 |
| R17 | Repetir um `POST` não duplica | 🧠 aplicação (`Idempotency-Key`) | 422 se corpo diferente |

> 🔎 Os códigos HTTP exatos de cada erro estão no `openapi.yaml` de cada API (`docs/contratos-rest/`), que é a fonte da verdade.

> 💡 **Os triggers de imutabilidade (R7 a R12) são a rede de segurança.** A regra de edição de template em rascunho é da aplicação (`RASCUNHO` é editável; `PUBLICADO` não). Quem mexe direto no banco ainda é barrado pelos triggers.

---

## 5. 🔒 Concorrência: como duas pessoas não se atropelam

O catálogo pode ser editado por mais de uma pessoa ao mesmo tempo. Três mecanismos evitam perda de dados:

```mermaid
flowchart TD
    subgraph L1["1️⃣ Lock otimista: data_version"]
        A1["Cada alteração incrementa data_version"]
        A2["ETag = 'data_version'"]
        A3["If-Match precisa bater"]
        A1 --> A2 --> A3
    end
    subgraph L2["2️⃣ Lock pessimista curto"]
        B1["Publicar: FOR UPDATE nos templates<br/>e FOR SHARE nos campos"]
        B2["Editar associação: FOR SHARE no template"]
        B3["lock_timeout de 2 s → 503 rápido"]
        B1 --> B3
        B2 --> B3
    end
    subgraph L3["3️⃣ Idempotência"]
        C1["Idempotency-Key guarda a resposta"]
        C2["Mesma chave + mesmo corpo = mesma resposta"]
        C3["Mesma chave + corpo diferente = erro"]
        C1 --> C2
        C1 --> C3
    end
```

| Mecanismo | Protege contra | Resposta quando falha |
|---|---|---|
| 🏷️ `ETag` + `If-Match` | sobrescrever edição de outra pessoa | 412 (versão desatualizada) ou 428 (faltou o header) |
| 🔒 Lock de linha | dois processos mexendo no mesmo template ao mesmo tempo | 503 (se esperar demais) |
| 🔁 `Idempotency-Key` | criar duas vezes por causa de retry de rede | devolve a mesma resposta; 422 se o corpo mudou |
| ⚡ Unicidade **deferida** | trocar a ordem de dois campos na mesma transação | a violação aparece só no `COMMIT` |

> ⏱️ Limites de tempo: `statement_timeout` de **5 s** e `lock_timeout` de **2 s** na escrita. Nenhuma operação deveria passar disso; se passar, o cliente recebe 503 e pode repetir.

### 🔀 Exemplo de corrida

```mermaid
sequenceDiagram
    autonumber
    participant A as 👩 Sessão A<br/>publica COMPBOL v2
    participant B as 👨 Sessão B<br/>edita template dele
    participant DB as 🐘 PostgreSQL

    A->>DB: BEGIN, FOR UPDATE no template
    B->>DB: BEGIN, FOR SHARE no template
    Note over B,DB: B espera: o lock de A não permite
    A->>DB: valida indexador 1 e COMMIT
    DB-->>B: lock liberado
    B->>DB: enxerga o estado já publicado
    DB-->>B: regra R9 impede a edição
    Note over A,B: Resultado: nunca dois estados conflitantes
```

Se duas sessões se cruzarem em travas, o PostgreSQL aborta uma delas com `40P01` (deadlock), e a aplicação **repete a transação**.

---

## 6. 🔐 Datas e controle de alteração

| Campo | Quem preenche | Observação |
|---|---|---|
| `data_hora_criacao` | o banco (`DEFAULT now()`) | a role de escrita **não** consegue alterar |
| `data_hora_atualizacao` | **a aplicação** a cada `UPDATE` | não há trigger; um `UPDATE` direto no `psql` não atualiza a data |
| `data_version` | **a aplicação** a cada `UPDATE` | é o lock otimista; **não** se chama `version` para não confundir com `versao` |

> ⚠️ **Cuidado:** um `UPDATE` feito à mão no `psql` **não renova** `data_hora_atualizacao` nem `data_version`. Isso quebra o `ETag` dos clientes. Para alterar dados de verdade, use a API.

---

## 7. 🕐 Fuso horário

- O banco usa `America/Sao_Paulo`.
- Todo `timestamptz` guarda um instante absoluto e é **exibido** em horário de São Paulo.
- O portal também mostra as datas nesse fuso.

---

## 8. 🧪 Como provar que as regras funcionam

O repositório tem duas provas executáveis. Ambas rodam no banco real e devolvem código de saída.

```mermaid
flowchart LR
    V1["🧪 verificar-catalogo.sql<br/>109 cenários em transação revertida"]
    V2["🔁 verificar-concorrencia.sh<br/>duas sessões psql de verdade"]
    V1 --> OK1["Esperado: 109 OK, 0 FALHA, saída 0"]
    V2 --> OK2["Esperado: VERIFICAÇÃO DE CONCORRÊNCIA OK, saída 0"]
```

Os comandos estão no [05 · Operação local](05-operacao-local.md), na seção de validação do catálogo.

---

## 9. 🌱 Seed de inspeção

O seed (`v1.0.07`) carrega dados para você inspecionar cada regra:

| Modelo | Versão | Situação | O que demonstra |
|---|:---:|---|---|
| `COMPPIX` | 1 | ⚪ INATIVO | versão retirada continua imutável |
| `COMPPIX` | 2 | 🟢 ATIVO | ativa; convive com outra ativa do mesmo código |
| `COMPPIX` | 3 | 🟡 RASCUNHO | editável; tem indexador 1, então pode ser publicada |
| `COMPTED` | 1 | 🟢 ATIVO | estrutural com os cinco indexadores |
| `COMPBOL` | 1 | 🟢 ATIVO | mínimo publicável: só o indexador 1 |
| `COMPBOL` | 2 | 🟡 RASCUNHO | **sem indexador 1**: a publicação é recusada |

---

## 10. 🗃️ Evolução do schema (histórico)

| Migration | O que mudou |
|---|---|
| `v1.0.00` | extensões, schema `catalogo`, timezone e `search_path` |
| `v1.0.01` a `v1.0.04` | tabelas de campo, templates, associações e modelo; view `vw_modelo_completo` |
| `v1.0.05` | triggers de imutabilidade e publicação |
| `v1.0.06` | roles de privilégio mínimo e grants por coluna |
| `v1.0.07` | seed de inspeção |
| `v1.0.08` | situação do template, rascunho sem partes, unicidade deferida, `chave_idempotencia` |
| `v1.0.09` | várias versões `ATIVO` por código; `UPDATE (situacao)` para a escrita |

O script de volta da `v1.0.09` está em `infra/local/postgres/rollback/rollback-v1.0.09.sql`.
