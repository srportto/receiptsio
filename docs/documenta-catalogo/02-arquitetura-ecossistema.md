# 🏗️ 02 · Arquitetura do ecossistema

Este documento mostra **todo o ecossistema que roda na sua máquina** para o catálogo: quem conversa com quem, em qual porta, com qual credencial e por quê.

> 📌 Para regras de negócio e modelo de dados, veja o [03 · Catálogo e modelo de dados](03-arquitetura-catalogo-e-modelo-de-dados.md).
> Para mexer no código, veja o [04 · Manutenção do backend](04-manutencao-backend.md).

---

## 🔑 Legenda dos ícones

| Ícone | Significado |
|:---:|---|
| 🙋 | pessoa usuária |
| 🖥️ | interface (portal web) |
| 📖 | API de **leitura** (query) |
| ✍️ | API de **escrita** (command) |
| 🐘 | banco de dados PostgreSQL |
| 🔀 | proxy (encaminha as chamadas) |
| 🔐 | credencial ou privilégio |
| 🚧 | previsto, ainda não implementado |

---

## 1. 🌍 Visão de contexto: quem usa o quê

```mermaid
flowchart LR
    U["🙋 Pessoa usuária<br/>(administra modelos)"]
    P["🖥️ Portal web<br/>gestao-comprovantesweb<br/>:5173"]
    Q["📖 API de leitura<br/>gestao-comprovantesquery<br/>:9080"]
    C["✍️ API de escrita<br/>gestao-comprovantescommand<br/>:9081"]
    DB[("🐘 PostgreSQL 18<br/>schemas catalogo + comprovantes<br/>:5432")]

    U -->|"navega e edita no navegador"| P
    P -->|"/api/query"| Q
    P -->|"/api/command"| C
    Q -->|"role catalogo_leitura 🔐<br/>só SELECT"| DB
    C -->|"role catalogo_escrita 🔐<br/>SELECT, INSERT, DELETE, UPDATE por coluna"| DB

    F["🚧 Previsto<br/>cache de leitura"]
    DB -. "futuro: carregador<br/>com catalogo_leitura" .-> F
```

**Em uma frase:** o portal é a única tela; ele lê pela API de leitura e escreve pela API de escrita; as duas APIs conversam com o mesmo banco, cada uma com a sua credencial. O banco tem dois schemas: `catalogo` (definição dos modelos) e `comprovantes` (documentos `jsonb` emitidos, desde a v1.0.10 — **não há banco NoSQL**).

---

## 2. 🧭 Quem fala com quem, em que porta

```mermaid
flowchart TB
    subgraph HOST["💻 Sua máquina (localhost)"]
        direction TB
        NAV["🌐 Navegador<br/>http://localhost:5173"]
        PORTAL["🖥️ Vite dev server<br/>127.0.0.1:5173<br/>🔀 proxy"]
        QRY["📖 Spring Boot — query<br/>localhost:9080"]
        CMD["✍️ Spring Boot — command<br/>localhost:9081"]

        subgraph DOCKER["🐳 Docker — rede receiptsio_postgres"]
            PG[("🐘 postgres18-receiptsio<br/>localhost:5432<br/>volume receiptsio_pg_data")]
        end
    end

    NAV -->|"HTTP, mesma origem"| PORTAL
    PORTAL -->|"/api/query/* → /*"| QRY
    PORTAL -->|"/api/command/* → /*"| CMD
    QRY -->|"JDBC :5432"| PG
    CMD -->|"JDBC :5432"| PG
```

> 💡 **Só o PostgreSQL roda em Docker** neste ambiente. As duas APIs e o portal rodam direto na máquina (com `mvn spring-boot:run` e `npm run dev`).
> O navegador **nunca** fala com `9080` ou `9081` diretamente: o proxy do Vite faz a ponte, e assim nenhuma API precisa de CORS.

### 🔢 Tabela de portas

| Peça | Porta | Variável para mudar | Observação |
|---|:---:|---|---|
| Portal | `5173` | `PORTAL_PORT` | só em loopback (`127.0.0.1`) |
| Query | `9080` | `SERVER_PORT` | 8080 evitada: faixa reservada do Windows em algumas máquinas |
| Command | `9081` | `SERVER_PORT` | mesma observação |
| PostgreSQL | `5432` | `DB_PORT` | pode ser trocada no `.env` (ex.: `5433`) |

---

## 3. 🔐 Credenciais: quem pode fazer o quê no banco

```mermaid
flowchart LR
    SU["👑 Superusuário<br/>DB_USER_NAME (ex.: docker)<br/>migrations e administração"]
    RL["📖 catalogo_leitura 🔐<br/>SELECT em tudo do catálogo<br/>exceto chave_idempotencia"]
    RE["✍️ catalogo_escrita 🔐<br/>SELECT, INSERT, DELETE<br/>UPDATE por coluna<br/>sem DDL"]

    SU -->|"cria tudo"| DB[("🐘 schema catalogo")]
    RL -->|"só lê"| DB
    RE -->|"lê e escreve,<br/>sem alterar schema"| DB

    QRY["📖 query"] --> RL
    CMD["✍️ command"] --> RE
```

| Role | Quem usa | Pode | Não pode |
|---|---|---|---|
| 👑 `docker` (superusuário) | você, em administração e testes | tudo | — (use com cuidado) |
| 📖 `catalogo_leitura` | a API de leitura | `SELECT` | escrever, ler `chave_idempotencia` |
| ✍️ `catalogo_escrita` | a API de escrita | inserir, apagar e atualizar **colunas permitidas** | `UPDATE` em `data_hora_criacao`, `id_modelo`/`versao` do modelo, DDL |

> 🛡️ **Por que duas roles?** Se a API de leitura for comprometida, ela ainda assim não consegue escrever no banco. O privilégio mínimo é imposto pelo próprio PostgreSQL, não só pelo código.

---

## 4. 🔄 Fluxos principais

### 4.1 📋 Abrir a lista de modelos (só leitura)

```mermaid
sequenceDiagram
    autonumber
    actor U as 🙋 Pessoa
    participant P as 🖥️ Portal
    participant Q as 📖 Query
    participant DB as 🐘 PostgreSQL

    U->>P: abre Modelos (situação=ATIVO)
    P->>Q: GET /api/query/modelos?situacao=ATIVO&page=…&size=20
    Q->>DB: SELECT ... FROM modelo (role catalogo_leitura)
    DB-->>Q: linhas da página (20 por página)
    Q-->>P: 200 JSON em camelCase
    P-->>U: 🟢 tabela com as versões ativas
```

### 4.2 ✏️ Salvar a lista de campos de um template (escrita com ETag)

```mermaid
sequenceDiagram
    autonumber
    actor U as 🙋 Pessoa
    participant P as 🖥️ Portal
    participant C as ✍️ Command
    participant DB as 🐘 PostgreSQL

    U->>P: abre o editor do rascunho
    P->>C: GET /templates-estruturais/{id}
    C->>DB: SELECT (role catalogo_escrita)
    DB-->>C: data_version = 3
    C-->>P: 200 + ETag: "3"
    U->>P: reordena campos e clica em Salvar
    P->>C: PUT /templates-estruturais/{id}/campos<br/>If-Match: "3"<br/>Idempotency-Key: uuid
    C->>DB: BEGIN, trava o template<br/>substitui associações, incrementa data_version
    alt versão ainda é 3
        DB-->>C: OK
        C-->>P: 200 + ETag: "4"
        P-->>U: ✅ salvo
    else alguém salvou antes (data_version = 4)
        C-->>P: 412 Versão desatualizada
        P-->>U: 🔄 recarregue e refaça
    end
```

### 4.3 🚀 Publicar um rascunho

```mermaid
sequenceDiagram
    autonumber
    actor U as 🙋 Pessoa
    participant P as 🖥️ Portal
    participant C as ✍️ Command
    participant DB as 🐘 PostgreSQL

    U->>P: clica em Publicar
    P->>C: POST /modelos/{id}/versoes/{v}/publicacao<br/>If-Match + Idempotency-Key
    C->>DB: BEGIN
    C->>DB: FOR UPDATE nos templates, FOR SHARE nos campos
    C->>DB: UPDATE templates → PUBLICADO
    C->>DB: UPDATE modelo → ATIVO
    alt regras atendidas
        DB-->>C: trigger aceita (indexador 1 existe)
        C->>DB: COMMIT
        C-->>P: 200 + ETag
        P-->>U: 🟢 versão ATIVA
    else regra violada
        DB-->>C: erro de regra (SQLSTATE 23514, check_violation)
        C->>DB: ROLLBACK
        C-->>P: erro de negócio em Problem Details (RFC 9457)
        P-->>U: ❌ mostra o motivo
    end
```

---

## 5. 🧱 Arquitetura interna de cada API (hexagonal)

As duas APIs Java seguem a **arquitetura hexagonal clássica**: o domínio no centro, sem dependência de framework, e a infraestrutura nas bordas.

```mermaid
flowchart LR
    subgraph ADAPT_IN["🔌 Adaptadores de entrada (infrastructure/web)"]
        CTL["Controllers REST<br/>ApiExceptionHandler"]
    end

    subgraph APP["⚙️ Aplicação (application/usecase)"]
        SVC["*Service<br/>orquestra e define transação"]
    end

    subgraph DOM["🧠 Domínio puro (domain)"]
        PIN["port/in<br/>casos de uso"]
        MOD["model<br/>regras e valores"]
        POUT["port/out<br/>o que o domínio precisa"]
        EXC["exception<br/>erros de negócio"]
    end

    subgraph ADAPT_OUT["🔌 Adaptadores de saída (infrastructure/persistence)"]
        JPA["JPA / JDBC<br/>entidades e SQL"]
    end

    DB[("🐘 PostgreSQL")]

    CTL --> PIN
    PIN --> SVC
    SVC --> MOD
    SVC --> POUT
    POUT -. "implementado por" .-> JPA
    JPA --> DB
    SVC -. "lança" .-> EXC
    EXC -. "vira Problem Details" .-> CTL
```

| Camada | Pasta | Regra de ouro |
|---|---|---|
| 🧠 Domínio | `domain/` | não importa Spring nem JPA |
| ⚙️ Aplicação | `application/` | orquestra casos de uso; define a transação |
| 🔌 Infraestrutura | `infrastructure/` | web, persistência e configuração; é a única camada que conhece HTTP, SQL e JPA |

---

## 6. 🚦 Ordem de subida do ambiente

```mermaid
flowchart TD
    A["1️⃣ 📄 Criar o .env na raiz<br/>copiar de .env.example"] --> B
    B["2️⃣ 🐘 Subir o PostgreSQL<br/>docker compose ... up -d --build"] --> C
    C{"3️⃣ ✅ healthy?<br/>pg_isready"} -- "não" --> B
    C -- "sim" --> D["4️⃣ 📖 Subir a query<br/>porta 9080"]
    C -- "sim" --> E["4️⃣ ✍️ Subir a command<br/>porta 9081"]
    D --> F["5️⃣ 🖥️ Subir o portal<br/>npm run dev — porta 5173"]
    E --> F
    F --> G["6️⃣ 🌐 Abrir http://localhost:5173"]
```

> ⚠️ A query e a command **sobem mesmo sem o banco** (a falta dele vira 503 por requisição). Por isso a ordem importa para o portal funcionar, mas não é um erro de subida.

---

## 7. 📦 Mapa de código do repositório

```mermaid
flowchart LR
    R["📁 receiptsio/"]
    R --> APPS["📁 apps/"]
    R --> DOCS["📁 docs/"]
    R --> INFRA["📁 infra/local/postgres/"]
    R --> OPSX["📁 openspec/"]

    APPS --> A1["🖥️ gestao-comprovantesweb"]
    APPS --> A2["📖 gestao-comprovantesquery"]
    APPS --> A3["✍️ gestao-comprovantescommand"]

    DOCS --> D1["📑 contratos-rest/<br/>openapi.yaml + Bruno"]
    DOCS --> D2["📚 documenta-catalogo/<br/>esta pasta"]

    INFRA --> I1["🧱 migrations/ v1.0.00 → v1.0.10"]
    INFRA --> I2["✅ verificar-catalogo.sql<br/>109 cenários"]
    INFRA --> I3["🔁 verificar-concorrencia.sh"]

    OPSX --> O1["📜 specs/ — comportamento esperado"]
```

---

## 8. 🚧 O que não existe (ainda)

Para não confundir ninguém com o que está no repositório mas não roda:

| Item | Situação |
|---|---|
| 🚧 Carregador de cache (Redis/Valkey) | previsto nos próximos passos; usa a role `catalogo_leitura` |
| 🚧 Emissão/consulta de comprovante na aplicação | o banco já existe (schema `comprovantes`, jsonb no próprio PostgreSQL — **não é NoSQL**, v1.0.10); falta a aplicação Java |
| 🚧 AWS local (Floci em `localhost:4566`) | citado em `openspec/config.yaml`; **não há código que o use hoje** |
| 🚧 Compose unificado na raiz | o `.env.example` menciona, mas **não existe** `docker-compose` na raiz: o compose atual é só o de `infra/local/postgres/` |
| 🚧 Dockerfile da command em orquestração | o `Dockerfile` existe, mas a command não está no compose local; roda com `mvn` |
| 🚧 CI no GitHub | a pasta `.github/` está vazia |
| 🔐 Autenticação | **propositalmente ausente**: é um protótipo de uso local; o controle de acesso fica para o gateway |
