# 🔧 04 · Manutenção do backend

Guia para **engenheiro novo de backend** que vai dar manutenção nas duas APIs do catálogo (`gestao-comprovantesquery` e `gestao-comprovantescommand`).

> 🧭 Leia antes: [02 · Arquitetura do ecossistema](02-arquitetura-ecossistema.md) e [03 · Catálogo e modelo de dados](03-arquitetura-catalogo-e-modelo-de-dados.md).
> Para subir o ambiente, veja o [05 · Operação local](05-operacao-local.md).

---

## 1. 🧰 O que você precisa instalar

| Ferramenta | Versão | Para quê |
|---|---|---|
| ☕ JDK | **25** (sem preview) | compilar e rodar as APIs |
| 📦 Maven | 3.9+ | build e testes |
| 🐳 Docker | ativo | PostgreSQL local e Testcontainers |
| 🟢 Node | **24+** | só se for mexer no portal |
| 📮 Bruno (opcional) | — | executar a coleção de contratos em `docs/contratos-rest/` |

---

## 2. 🗺️ Por onde começar a ler o código

```mermaid
flowchart TD
    START["👋 Comece aqui"] --> C1["📄 openapi.yaml<br/>o que a API promete"]
    C1 --> C2["🎛️ Controller<br/>infrastructure/web"]
    C2 --> C3["⚙️ *Service<br/>application/usecase"]
    C3 --> C4["🧠 Modelo e regras<br/>domain/model"]
    C3 --> C5["🔌 Porta de saída<br/>domain/port/out"]
    C5 --> C6["🗃️ Adaptador<br/>infrastructure/persistence"]
    C6 --> C7["🐘 SQL e migrations<br/>infra/local/postgres"]
```

> 💡 A ordem acima é a melhor para entender **uma operação do início ao fim**. Escolha uma rota (ex.: `PUT /templates-estruturais/{id}/campos`) e percorra essa trilha.

---

## 3. 🔁 O caminho de uma requisição de escrita

Exemplo: `PATCH /modelos/{idModelo}/versoes/{versao}` (alterar um rascunho).

```mermaid
sequenceDiagram
    autonumber
    participant H as 🌐 Cliente
    participant CT as 🎛️ Controller
    participant UC as ⚙️ Service (usecase)
    participant D as 🧠 Domínio
    participant A as 🗃️ Adaptador JPA
    participant DB as 🐘 PostgreSQL

    H->>CT: PATCH + If-Match + corpo merge-patch
    CT->>CT: valida cabeçalhos e tamanho do corpo
    CT->>UC: comando (dados já convertidos)
    UC->>A: carrega o modelo (com trava)
    A->>DB: SELECT ... FOR UPDATE
    DB-->>A: linha + data_version
    A-->>UC: Modelo de domínio
    UC->>UC: compara If-Match com data_version (412 se diferente)
    UC->>D: aplica a alteração (regras de negócio)
    D-->>UC: modelo alterado (ou exceção de domínio)
    UC->>A: salva
    A->>DB: UPDATE ... data_version + 1, data_hora_atualizacao = now()
    DB-->>A: OK
    A-->>UC: ok
    UC-->>CT: resultado
    CT-->>H: 200 + ETag novo
```

### 🧱 Regra de dependência

```mermaid
flowchart LR
    W["infrastructure/web"] --> P1["domain/port/in"]
    P1 --> APP["application/usecase"]
    APP --> M["domain/model"]
    APP --> P2["domain/port/out"]
    P2 -. "implementado por" .-> PERS["infrastructure/persistence"]
    PERS --> DB[("🐘")]

    style M fill:#e8f5e9,stroke:#2e7d32
    style P1 fill:#e8f5e9,stroke:#2e7d32
    style P2 fill:#e8f5e9,stroke:#2e7d32
```

> 🟢 Verde = domínio. **Nunca** faça o domínio importar Spring, JPA ou SQL. Se você se pegar fazendo isso, a regra provavelmente deveria ser uma porta de saída.

---

## 4. 🛠️ Receitas de manutenção

### 4.1 ➕ Adicionar um endpoint novo (escrita)

Siga esta ordem. Pular o passo 1 é o erro mais comum.

```mermaid
flowchart LR
    A["1️⃣ 📄 Contrato<br/>openapi.yaml"] --> B["2️⃣ 🧪 Teste de contrato<br/>falhando"]
    B --> C["3️⃣ 🧠 Regra no domínio<br/>+ teste unitário"]
    C --> D["4️⃣ ⚙️ Caso de uso<br/>port/in + *Service"]
    D --> E["5️⃣ 🎛️ Controller<br/>+ mapeamento de erro"]
    E --> F["6️⃣ ✅ mvn test<br/>saída lida"]
```

1. **Contrato:** adicione a rota e os status em `docs/contratos-rest/gestao-comprovantescommand/openapi.yaml`.
2. **Teste de contrato:** escreva o teste que valida a resposta contra o `yaml`. Ele deve **falhar** antes da implementação.
3. **Domínio:** crie a regra (ou o valor, ou a exceção de negócio) em `domain/`.
4. **Caso de uso:** declare a interface em `domain/port/in` e implemente em `application/usecase`.
5. **Controller:** exija `If-Match` nas alterações e `Idempotency-Key` nos `POST`. Mapeie erros em `ApiExceptionHandler`.
6. **Prova:** rode `mvn test` e leia a saída. Só então diga que está pronto.

> ⚠️ **Não crie** anotação OpenAPI no código: a fonte da verdade é o `yaml`. Os testes de contrato são o que segura as duas coisas iguais.

### 4.2 🗃️ Adicionar uma coluna ou uma tabela

```mermaid
flowchart TD
    M1["1️⃣ Nova migration<br/>v1.0.XX.-descricao.sql<br/>em infra/local/postgres/migrations"] --> M2
    M2["2️⃣ Grants para a role de escrita<br/>(tabela nova = lista de colunas)"] --> M3
    M3["3️⃣ Mapear no adaptador JPA<br/>ou no SQL do Jdbc"] --> M4
    M4["4️⃣ Teste com o banco real<br/>verificar-catalogo.sql + testes"] --> M5
    M5["5️⃣ Script de volta<br/>em rollback/"]
```

Pontos que derrubam muita gente:

| Armadilha | Consequência | Como evitar |
|---|---|---|
| 🔒 Tabela nova **sem grant** para `catalogo_escrita` | `permission denied` na escrita | liste as colunas do `UPDATE` na migration |
| 🔁 Editar migration **já aplicada** | o volume existente não reaplica | crie **uma migration nova**; em dev, `down -v` recria tudo |
| 🧬 Esquecer `data_hora_atualizacao` no `UPDATE` | a data fica velha | a aplicação renova, não o banco |
| 🔢 Esquecer de incrementar `data_version` | o `ETag` não muda e a edição concorrente passa | toda alteração incrementa |
| 🗑️ Remover coluna usada pelo `GRANT` | migration quebra | revogue antes, depois remova |

> 💡 Para quem usa **JPA**: `@Version` em `data_version`, `@UpdateTimestamp` em `data_hora_atualizacao` e `updatable = false` em `data_hora_criacao`.
> Para a **query** (JDBC), não há entidade: o SQL fica no `*Jdbc` e o resultado vira um modelo de domínio.

### 4.3 📏 Criar uma regra de negócio nova

Pergunte: **onde essa regra precisa valer?**

| Se a regra… | Ponha em… | Motivo |
|---|---|---|
| depende só dos dados que o usuário enviou | 🧠 `domain/model` | teste rápido, sem banco |
| depende de outro registro do banco | ⚙️ `*Service`, com trava se preciso | precisa de consistência na transação |
| tem que valer até para quem mexe no `psql` | 🗄️ trigger ou constraint na migration | é a rede de segurança do banco |

> ⚠️ Regra só na aplicação pode ser contornada por SQL manual. Regra só no banco gera mensagens ruins para o usuário. Quando for importante, **as duas**.

### 4.4 🚨 Adicionar um erro novo para o cliente

1. Crie a exceção em `domain/exception/` (herdando de `ExcecaoDeDominio`).
2. Mapeie em `ApiExceptionHandler` com o status certo.
3. Documente o status em `openapi.yaml`.
4. Escreva um teste de contrato que provoque o erro.

---

## 5. 🚦 Mapeamento de erros HTTP (command)

| Situação | Status | Exceção ou origem |
|---|:---:|---|
| Corpo inválido ou parâmetro inválido | **400** | validação e `EntradaInvalidaException` |
| Recurso inexistente | **404** | `RecursoNaoEncontradoException` |
| Campo com nome e tipo repetidos | **409** | `CampoJaExisteException` |
| Modelo que já existe | **409** | `ModeloJaExisteException` |
| Alterar algo publicado (`ATIVO`/`INATIVO`/template `PUBLICADO`) | **409** | `ModeloPublicadoException`, `TemplatePublicadoException` |
| Conflito detectado pelo banco | **409** | `ConflitoNoBancoException` |
| Regra de negócio ou referência inexistente | **422** | `PrecondicaoNaoAtendidaException`, `ReferenciaInexistenteException` |
| `Idempotency-Key` reutilizada com corpo diferente | **422** | `ChaveIdempotenciaReutilizadaException` |
| `If-Match` ausente | **428** | `IfMatchAusenteException` |
| `ETag` desatualizado | **412** | `VersaoDesatualizadaException` |
| Corpo grande demais | **413** | `CorpoExcedidoException` (limite de 64 KB) |
| Banco indisponível, lock ou `statement_timeout` | **503** | SQLSTATE `55P03`, `57014`, `40P01`, `40001` |

> 📄 Todas as respostas de erro seguem **RFC 9457 (Problem Details)**, `application/problem+json`. O mapeamento completo está em `ApiExceptionHandler.java`.

---

## 6. 🧪 Como testar

| Tipo de teste | Onde | O que prova | Precisa de |
|---|---|---|---|
| 🧠 Unitário | `src/test/.../domain` | regra de negócio | nada |
| 🧩 Aplicação | `src/test/.../application` | caso de uso com portas simuladas | nada |
| 📄 Contrato | `src/test/.../infrastructure/web` | resposta bate com o `openapi.yaml` | nada |
| 🐘 Persistência | `src/test/.../infrastructure/persistence` | SQL e regras reais do banco | **Docker** e a imagem do catálogo |

```bash
mvn test              # roda tudo; leia o resumo no final
```

> 🐘 Os testes de persistência sobem um **PostgreSQL real** com Testcontainers. Eles aplicam as migrations de `infra/local/postgres/migrations` e usam o seed. A imagem precisa estar construída (veja o [05 · Operação local](05-operacao-local.md)).

### 🚫 Regras de prova

- ✅ **Prova é o teste executado com saída lida.**
- ❌ `-DskipTests` **nunca** é prova de nada. Ele só empacota.
- ❌ "compila" não é "funciona".

---

## 7. ⚙️ Configuração e ambiente

| Assunto | Onde | Observação |
|---|---|---|
| Conexão e pool | `application.yml` → `spring.datasource` | command: 5 conexões; query: 10 |
| Timeouts | command: `statement_timeout` 5 s, `lock_timeout` 2 s; query: `query-timeout` 5 s | nenhuma consulta deve passar disso |
| Subida sem banco | `initialization-fail-timeout: -1` | a API sobe; o banco fora vira 503 por requisição |
| Probes | `/actuator/health/liveness`, `/readiness` | readiness **não** depende do banco |
| Logs | JSON (`logstash`), uma linha por evento | `level root: INFO` |
| Graceful shutdown | 30 s por fase | termina requisições em voo |

> 🧮 **Conta de conexões:** cada réplica da query abre até 10 conexões, e a command abre até 5. Some tudo contra `max_connections` do PostgreSQL antes de subir mais réplicas.

---

## 8. 🩺 Diagnóstico rápido

```mermaid
flowchart TD
    P["🩺 Algo não responde"] --> Q1{"A API sobe?"}
    Q1 -- "Não" --> A1["📛 Veja a mensagem:<br/>variável obrigatória ausente?<br/>DB_NAME ou senha da role"]
    Q1 -- "Sim" --> Q2{"Responde 503 em tudo?"}
    Q2 -- "Sim" --> A2["🐘 Confira o banco:<br/>GET /actuator/health/dependencias"]
    Q2 -- "Não" --> Q3{"Erro de permissão?"}
    Q3 -- "permission denied" --> A3["🔒 Falta grant para a role<br/>catalogo_escrita"]
    Q3 -- "Não" --> Q4{"412 em loop?"}
    Q4 -- "Sim" --> A4["🔄 O cliente está usando ETag velho:<br/>releia o recurso antes de editar"]
    Q4 -- "Não" --> A5["📜 Leia os logs JSON<br/>e a migration mais recente"]
```

| Sintoma | Causa mais provável | Ação |
|---|---|---|
| Subida falha citando uma variável | `DB_NAME` ou senha não exportada | exporte as variáveis na sessão |
| `permission denied` na escrita | tabela ou coluna sem grant | migration nova com o `GRANT` |
| Campo mudou no banco e a API não reflete | cache ou `data_version` não incrementado | verifique o `UPDATE` do adaptador |
| 503 esporádico na escrita | `lock_timeout` com outra transação segurando | veja transações abertas no banco |
| Migration nova não aparece | volume já existente | `down -v` e `up` (só em dev) |

---

## 9. ✅ Checklist antes de abrir um PR

- [ ] O contrato `openapi.yaml` foi atualizado, se a API mudou.
- [ ] Há teste que **falhou antes** e **passa agora**.
- [ ] `mvn test` rodou e a saída foi lida.
- [ ] Nenhuma regra de domínio importa Spring, JPA ou SQL.
- [ ] Toda alteração incrementa `data_version` e renova `data_hora_atualizacao`.
- [ ] Nova tabela ou coluna tem migration **e** grant para `catalogo_escrita`.
- [ ] Comentários em código estão em português.
- [ ] Nenhum segredo entrou no diff (`.env` fica fora).

---

## 10. ⚠️ Pontos de atenção conhecidos

| Item | Situação |
|---|---|
| 🔐 Sem autenticação | propositalmente, nas APIs. O controle de acesso é do gateway, ainda não existe |
| 🔁 Sem ferramenta de migration | as migrations são scripts do Postgres. Flyway ou Liquibase entram quando houver uma aplicação em produção |
| 🚫 Sem rota para `ATIVO ↔ INATIVO` | o banco permite, a API não expõe (ver o [03](03-arquitetura-catalogo-e-modelo-de-dados.md), seção de ciclo de vida) |
| 🧪 Sem CI | a pasta `.github/` está vazia: as provas são rodadas à mão |
| 🐳 Command sem orquestração local | o `Dockerfile` existe, mas a API roda com `mvn` |
