# 🐳 05 · Operação local

Passo a passo para **subir, validar, usar e derrubar** o ambiente do catálogo na sua máquina.

> 🧭 Leia antes: [02 · Arquitetura do ecossistema](02-arquitetura-ecossistema.md), para entender o que cada peça faz e em qual porta.

---

## 1. 🧰 Pré-requisitos

| ✅ | Ferramenta | Versão | Observação |
|:---:|---|---|---|
| ☐ | 🐳 Docker Desktop | ativo | sobe o PostgreSQL e as imagens de teste |
| ☐ | ☕ JDK | 25 | para as APIs |
| ☐ | 📦 Maven | 3.9+ | para as APIs |
| ☐ | 🟢 Node.js | 24+ | para o portal |
| ☐ | 🐚 Git Bash | — | os comandos de exemplo são de shell `bash` |

> 🪟 **No Windows**, use o **Git Bash** para os comandos abaixo. O PowerShell 5.1 trata a codificação UTF-8 de forma diferente e não carrega o `.env` do mesmo jeito.

---

## 2. 📄 Passo 0: criar o `.env`

Os segredos ficam em **um único arquivo**, na raiz do repositório, que **não vai para o Git**.

```bash
cp .env.example .env
# depois, edite .env e defina as senhas
```

| Variável | Para quê | Exemplo |
|---|---|---|
| `DB_NAME` | nome do banco | `db-receiptsio` |
| `DB_PORT` | porta no seu computador | `5432` |
| `DB_USER_NAME` | superusuário do container | `docker` |
| `DB_PASSWORD` | senha do superusuário | *(defina a sua)* |
| `DB_CATALOGO_LEITURA_PASSWORD` | senha da role de leitura | *(defina a sua)* |
| `DB_CATALOGO_ESCRITA_PASSWORD` | senha da role de escrita | *(defina a sua)* |

> ⚠️ Se o `.env` tiver fim de linha do Windows (CRLF), o shell pode guardar o `\r` no fim de cada valor. Se a autenticação falhar sem motivo aparente, converta o arquivo para LF.

---

## 3. 🗺️ Visão da subida

```mermaid
flowchart TD
    S0["📄 Passo 0<br/>criar o .env"] --> S1
    S1["🐘 Passo 1<br/>subir o PostgreSQL"] --> S2
    S2{"✅ Passo 2<br/>status healthy?"} -- "não" --> S1
    S2 -- "sim" --> S3
    S3["📖 Passo 3<br/>subir a query :9080"] --> S5
    S4["✍️ Passo 4<br/>subir a command :9081"] --> S5
    S5["🖥️ Passo 5<br/>subir o portal :5173"] --> S6
    S6["🌐 Passo 6<br/>abrir o navegador"]

    S3 -.-> S4
```

---

## 4. 🐘 Passo 1: subir o PostgreSQL

A partir da pasta do banco:

```bash
cd infra/local/postgres
docker compose --env-file ../../../.env -f postgres-db-v18.yml up -d --build
docker compose --env-file ../../../.env -f postgres-db-v18.yml ps
```

Espere o status **`healthy`** (cerca de 10 segundos). Depois confirme:

```bash
set -a; . ../../../.env; set +a     # carrega as variáveis na sessão
docker exec postgres18-receiptsio pg_isready -U "$DB_USER_NAME" -d "$DB_NAME"
# esperado: accepting connections
```

> 🧱 Na primeira subida, o Docker roda as **migrations** e o **seed** de `infra/local/postgres/migrations/`, em ordem. Nas próximas, com o volume já criado, elas **não rodam de novo**.

---

## 5. ☕ Passo 2 e 3: subir as APIs

Abra um terminal para cada API. As variáveis precisam estar **na sessão** (o Spring Boot não lê o `.env` sozinho).

**📖 Query (leitura, porta 9080):**

```bash
set -a; . ./.env; set +a          # a partir da raiz do repositório
cd apps/gestao-comprovantesquery
mvn spring-boot:run
```

**✍️ Command (escrita, porta 9081):**

```bash
set -a; . ./.env; set +a
cd apps/gestao-comprovantescommand
mvn spring-boot:run
```

Confirme cada uma:

```bash
curl -s http://localhost:9080/actuator/health/liveness   # query
curl -s http://localhost:9081/actuator/health/liveness   # command
curl -s http://localhost:9080/actuator/health/dependencias # estado do banco (diagnóstico)
```

---

## 6. 🖥️ Passo 4: subir o portal

```bash
cd apps/gestao-comprovantesweb
npm install                # só na primeira vez
npm run dev
```

Abra **http://localhost:5173** no navegador.

> 💡 Se a query ou a command estiverem em outra porta, ajuste `QUERY_URL` e `COMMAND_URL` antes do `npm run dev`.

---

## 7. ✅ Validar o catálogo (as provas)

Duas provas executáveis, ambas com código de saída lido (`0` = tudo certo).

**🧪 Regras de dados (109 cenários, em transação revertida, nada é gravado):**

```bash
cd infra/local/postgres
docker exec -i postgres18-receiptsio psql -v ON_ERROR_STOP=1 -U "$DB_USER_NAME" -d "$DB_NAME" < verificar-catalogo.sql
echo "saída: $?"
# esperado: "Cenários: 109  OK: 109  FALHA: 0", "VERIFICAÇÃO OK" e saída 0
```

**🔁 Concorrência (publicar × editar, duas sessões reais, ~10 s):**

```bash
cd infra/local/postgres
./verificar-concorrencia.sh
echo "saída: $?"
# esperado: "VERIFICAÇÃO DE CONCORRÊNCIA OK" e saída 0
```

> ⚠️ `-DskipTests` **não** é prova. Para provar as APIs, rode `mvn test` em cada uma e leia o resumo.

---

## 8. 🔎 Inspecionar o banco

```bash
docker exec -it postgres18-receiptsio psql -U "$DB_USER_NAME" -d "$DB_NAME"
```

```sql
-- situação de todos os modelos do seed
SELECT id_modelo, versao, situacao FROM catalogo.modelo ORDER BY 1, 2;

-- modelo completo, como a query carrega
SELECT * FROM catalogo.vw_modelo_completo WHERE id_modelo = 'COMPPIX' AND versao = 2;
```

### 🌱 O seed de inspeção

| Modelo | Versão | Situação | Para que serve |
|---|:---:|---|---|
| `COMPPIX` | 1 | ⚪ INATIVO | ver uma versão imutável |
| `COMPPIX` | 2 | 🟢 ATIVO | ver uma versão ativa |
| `COMPPIX` | 3 | 🟡 RASCUNHO | testar a edição e a publicação |
| `COMPTED` | 1 | 🟢 ATIVO | estrutural com os 5 indexadores |
| `COMPBOL` | 1 | 🟢 ATIVO | mínimo publicável |
| `COMPBOL` | 2 | 🟡 RASCUNHO | **sem indexador 1**: a publicação é recusada |

### 🔑 Entrar com as roles

```bash
docker exec -it postgres18-receiptsio psql -U catalogo_leitura -d "$DB_NAME"   # só leitura
docker exec -it postgres18-receiptsio psql -U catalogo_escrita -d "$DB_NAME"   # escrita, sem DDL
```

> 🔐 Dentro do container não há senha (acesso local confiável). Pelo **host** (`localhost:5432`) ou por outra conexão de rede, a senha é exigida.

---

## 9. 📮 Testar os contratos com o Bruno (opcional)

Os contratos têm uma coleção de requisições, em `docs/contratos-rest/`:

1. Instale o [Bruno](https://www.usebruno.com/).
2. Abra a pasta `docs/contratos-rest/gestao-comprovantescommand/bruno/` (ou a de `gestao-comprovantesquery/bruno/`).
3. Escolha o ambiente **local**.
4. Na **command**, execute as pastas **na ordem** (`1-montagem`, `2-casos-de-erro`, `3-clone-e-publicacao`).

> ⚠️ Na command a ordem importa: os scripts encadeiam ids e `ETag` entre as requisições. A coleção da **query** é de consultas independentes (`campos`, `modelos`, `templates`).

---

## 10. ⏹️ Parar e limpar

```mermaid
flowchart LR
    A["⏹️ Parar as APIs e o portal<br/>Ctrl + C"] --> B["🐘 Parar o banco<br/>preserva os dados"]
    B --> C{"🧹 Quer zerar tudo?"}
    C -- "não" --> D["✅ Fim"]
    C -- "sim" --> E["🗑️ down -v<br/>apaga o volume"]
    E --> F["🔁 up -d --build<br/>migrations e seed rodam de novo"]
```

```bash
cd infra/local/postgres
docker compose --env-file ../../../.env -f postgres-db-v18.yml down       # para e preserva os dados

docker compose --env-file ../../../.env -f postgres-db-v18.yml down -v    # para e APAGA os dados
docker compose --env-file ../../../.env -f postgres-db-v18.yml up -d --build
```

> ⚠️ `down -v` apaga **todos** os dados do catálogo local. Use só quando quiser recomeçar do zero.

---

## 11. 🆘 Solução de problemas

```mermaid
flowchart TD
    P["🆘 Problema"] --> Q1{"🐘 O banco está healthy?"}
    Q1 -- "não" --> A1["📜 docker logs postgres18-receiptsio<br/>procure ERROR"]
    A1 --> A1b{"Erro de senha ou variável?"}
    A1b -- "Variável ausente" --> A1c["📄 Complete o .env (Passo 0)"]
    A1b -- "Porta ocupada" --> A1d["🔌 Troque DB_PORT no .env<br/>ex.: 5433"]
    Q1 -- "sim" --> Q2{"📖 / ✍️ respondem?"}
    Q2 -- "não" --> A2["🔌 Porta ocupada ou API não subiu<br/>veja o log do mvn"]
    Q2 -- "sim" --> Q3{"🖥️ O portal carrega dados?"}
    Q3 -- "não" --> A3["🔀 Confira QUERY_URL e COMMAND_URL<br/>e se as APIs estão nas portas certas"]
    Q3 -- "sim" --> A4["✅ Tudo certo"]
```

| Sintoma | Causa provável | Solução |
|---|---|---|
| `DB_PASSWORD não definida` | `.env` ausente ou incompleto | copie o `.env.example` e preencha |
| `Database already exists` ou volume já existe | volume antigo com dados | `down -v` e depois `up` (apaga os dados) |
| Migrations não rodaram | o volume já existia | o init só roda com volume **vazio**: `down -v` |
| Porta `5432` ocupada | outro PostgreSQL na máquina | defina `DB_PORT=5433` no `.env` |
| Porta `8080` não sobe no Windows | faixa reservada pelo Windows (Hyper-V/WSL) em algumas máquinas | o projeto usa `9080` e `9081` de propósito |
| `pg_isready` falha | container ainda subindo | aguarde o `healthy` (até ~10 s) |
| Autenticação falha no host | senha errada ou `.env` com CRLF | confira a senha e converta para LF |
| Verificação falha com código `3` | um cenário violou a regra | a linha `FALHA` mostra o SQLSTATE e a mensagem |
| Teste de persistência não sobe | imagem do catálogo não construída | rode o `up -d --build` do Passo 1 antes |
| API sobe, mas responde 503 | banco fora do ar ou lento | confira `/actuator/health/dependencias` |

---

## 12. 🔢 Mapa de portas (resumo)

| Peça | Porta | Como mudar |
|---|:---:|---|
| 🖥️ Portal | `5173` | `PORTAL_PORT` |
| 📖 Query | `9080` | `SERVER_PORT` |
| ✍️ Command | `9081` | `SERVER_PORT` |
| 🐘 PostgreSQL | `5432` | `DB_PORT` no `.env` |

> 🚧 **Não existe** `docker-compose` na raiz do repositório. O compose atual é o de `infra/local/postgres/`, que sobe **só o banco**. As APIs e o portal rodam direto na máquina.
