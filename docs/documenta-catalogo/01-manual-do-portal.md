# 🙋 01 · Manual do portal

Este manual é para quem **usa** o portal de gestão de comprovantes. Não precisa saber programar.

Ao final você saberá: ✅ criar um modelo novo · ✅ editar um rascunho · ✅ montar a lista de campos · ✅ clonar uma versão existente · ✅ publicar · ✅ entender os avisos da tela.

> 💡 **Antes de começar:** o portal precisa estar aberto em `http://localhost:5173`. Se a tela não carregar, veja a seção **🆘 Se algo não funcionar**, mais abaixo. Para subir o ambiente, veja o [05 · Operação local](05-operacao-local.md).

---

## 🧭 1. Conhecendo a tela

O menu lateral tem três entradas:

| Menu | O que você encontra |
|---|---|
| 📋 **Modelos** | a lista de todos os modelos e de todas as versões. É a tela inicial. |
| 🔢 **Campos** | o dicionário de campos reutilizáveis (ex.: `valor`, `data_hora_transacao`). |
| 🧩 **Templates** | as estruturas (estrutural e variável) que compõem os modelos. |

### 🏷️ Situações, com cores

| Situação | Cor | O que significa | Pode editar? |
|---|---|---|---|
| 🟡 **Rascunho** | amarelo | em montagem | ✅ sim |
| 🟢 **Ativo** | verde | publicado e em uso | ❌ não |
| ⚪ **Inativo** | cinza | publicado, mas retirado de uso | ❌ não |
| 🔵 **Publicado** (template) | azul | template já usado por um modelo publicado | ❌ não (só copiar) |

---

## 📋 2. Ver a lista de modelos

1. Abra **Modelos**.
2. Use o filtro de **situação**: *Todos*, *Rascunhos*, *Ativos* ou *Inativos*.
3. Use o campo **idModelo** para procurar um código (ex.: `COMPPIX`).

> 🔗 Os filtros ficam na **URL**. Recarregar a página ou mandar o link para um colega mantém a mesma visão.

Uma lista vazia mostra uma mensagem, e não um erro. Isso só quer dizer que nada atende ao filtro.

---

## 🆕 3. Criar um modelo novo

```mermaid
flowchart TD
    A["🆕 Clicar em Novo modelo"] --> B["✏️ Digitar o código<br/>(ex.: COMPDOC)"]
    B --> C{"🔎 O código já existe?"}
    C -- "Não" --> D["📝 Escrever a descrição"]
    D --> E["🧩 Escolher os templates<br/>ou marcar 'definir depois'"]
    E --> F["💾 Criar"]
    F --> G["✅ Abre o editor do rascunho<br/>versão 1"]
    C -- "Sim" --> H["📜 A tela mostra as versões existentes"]
    H --> I["📄 Usar Clonar numa versão<br/>(veja a seção 6)"]
```

**Passo a passo:**

1. Em **Modelos**, clique em **Novo modelo**.
2. Digite o **código** (`idModelo`). Ele aceita **letras maiúsculas, números e `_`**, até **10 caracteres**. Letras minúsculas viram maiúsculas sozinhas. Espaço não é aceito.
3. Espere um instante: o portal confere se o código já existe, **sem enviar nada**.
   - Se **não existe**, aparecem os seletores de template.
   - Se **existe**, aparecem as versões dele, cada uma com o botão **Clonar**.
4. Escreva a **descrição** (obrigatória, até 1000 caracteres).
5. Em cada template, escolha um existente ou deixe em **definir depois**.
6. Clique em **Criar**. O portal abre o editor da versão **1** em rascunho.

> ⚠️ **Código inválido** (ex.: `comp pix`): o campo fica vermelho, aponta o espaço e o envio fica bloqueado até corrigir.

> ℹ️ **Você não escolhe o número da versão.** O sistema atribui: 1, 2, 3...

---

## ✏️ 4. Editar um rascunho

Só rascunhos podem ser editados. Abra o modelo (🟡) e clique em **Editar**.

O editor tem estas partes:

```mermaid
flowchart LR
    subgraph Editor["✏️ Editor do rascunho"]
        D["📝 Descrição do modelo"]
        S["🧱 Template estrutural<br/>(indexadores 1 a 5)"]
        V["🧩 Template variável<br/>(campos complementares)"]
        C["✔️ Checklist de publicação"]
    end
    S --> L1["📋 Lista de campos"]
    V --> L2["📋 Lista de campos"]
```

### 🔄 Trocar, desvincular ou criar um template

| Ação | O que acontece |
|---|---|
| **Usar** | vincula um template existente ao modelo (quando o bloco está vazio). |
| **Trocar** | troca o template vinculado por outro. Se houver alterações não salvas, o portal **pede confirmação**. |
| **Desvincular** | tira o template do modelo. Ele **continua no catálogo**; só o vínculo some. |
| **Renomear** | muda o nome e a descrição do template enquanto ele for rascunho. |

> 💡 Trocar ou desvincular **nunca apaga** o template. Ele continua disponível na aba **Templates** para ser usado em outro modelo.

### 🔒 Template publicado vinculado

Se o modelo usa um template 🔵 **Publicado**, a lista de campos aparece **somente para leitura**. Para mudar, use **Copiar para editar**: o portal cria uma cópia em rascunho, vincula a cópia ao seu modelo e deixa o publicado intacto.

---

## 🔢 5. Montar a lista de campos

Dentro de um template, a lista de campos é onde o trabalho acontece.

| O que fazer | Como |
|---|---|
| 🔍 **Achar um campo** | busque por nome e tipo, e clique em **Adicionar** |
| 🆕 **Criar um campo novo** | use o atalho dentro do editor (ex.: `codigo_autenticacao`, tipo `TEXTO`). A lista em edição não se perde. |
| ↕️ **Reordenar** | mude a ordem dos itens |
| 🗑️ **Remover** | tire o campo da lista |
| 🔢 **Indexador (1 a 5)** | marque a posição. **Só existe no template estrutural.** |
| ☑️ **Aceita nulo ou vazio** | marque se o campo pode vir vazio. |
| 📝 **Descrição no template** | um texto específico para este template (diferente da descrição base do campo). |
| 💾 **Salvar** | envia a lista **inteira** de uma vez. |

### 🚫 Regras que a tela impede antes de salvar

| Regra | O que a tela faz |
|---|---|
| Campo repetido na lista | a linha repetida mostra o erro e o salvar não envia |
| Duas ordens iguais | a tela aponta a ordem repetida |
| Dois indexadores com o mesmo número | a tela aponta o indexador repetido |
| Indexador que aceita vazio | a tela aponta a regra e não deixa salvar |
| Mais de 200 itens no template | a tela não deixa salvar |

> 🔔 **Campo usado por um modelo publicado** não pode mudar de **nome** nem de **tipo**. A descrição base pode mudar.

### 🔢 Exemplo: montar o template estrutural

1. Adicione `id_transacao` e marque **indexador 1**.
2. Adicione `valor` como campo comum.
3. Clique em **Salvar**. A tela mostra o template atualizado.

---

## ✔️ 6. Clonar uma versão

**Clonar** cria uma **nova versão** de um modelo, sempre em **rascunho**. Use para evoluir um modelo sem mexer no que já está publicado.

1. No detalhe de qualquer versão (ativa, inativa ou rascunho), clique em **Clonar**.
2. Confirme a **descrição** (vem preenchida com a da origem; pode mudar).
3. Em cada template, escolha:
   - **copiar da origem** (padrão): gera uma cópia do template;
   - **definir depois**: deixa vazio;
   - ou um template existente.
4. Confirme. O portal abre o editor da versão nova.

> 💡 Depois de clonar, você pode renomear os templates copiados sem afetar a versão original.

---

## 🚀 7. Publicar um rascunho

Publicar transforma o rascunho em **versão ativa**. Isso é **definitivo**: a versão não volta a rascunho e não pode mais ser alterada.

```mermaid
flowchart TD
    P["🚀 Clicar em Publicar"] --> Q{"✔️ Checklist"}
    Q --> T1{"🧱 Tem template estrutural?"}
    Q --> T2{"🧩 Tem template variável?"}
    Q --> T3{"🔢 Tem campo na posição 1?"}
    T1 -- "Não" --> X["❌ Pendência"]
    T2 -- "Não" --> X
    T3 -- "Não" --> X
    T1 -- "Sim" --> OK
    T2 -- "Sim" --> OK
    T3 -- "Sim" --> OK["✅ Tudo certo"]
    OK --> Pub["📤 Envia a publicação"]
    X --> Pub
    Pub --> R{"🏁 Resposta do sistema"}
    R -- "Aceita" --> A["🟢 Versão vira ATIVO<br/>e os templates viram PUBLICADO"]
    R -- "Recusa" --> E["🔴 A tela mostra o motivo"]
```

### ✔️ O checklist

O checklist aparece no detalhe e no editor do rascunho:

- ✅ Template estrutural vinculado
- ✅ Template variável vinculado
- ✅ Campo com indexador na posição **1**

> ⚠️ **O checklist é só um guia.** O botão **Publicar** fica disponível mesmo com pendências. Quem decide é o sistema: se faltar algo, a publicação é recusada e a tela explica por quê.

---

## 📜 8. Entendendo os avisos e as mensagens

| O que você vê | O que significa | O que fazer |
|---|---|---|
| 🔒 **Lista só para leitura** | o template é publicado | use o botão **Copiar para editar** |
| 🟡 **Template "não vinculado"** | o modelo não tem esse template | use **Usar** para vincular um existente, ou crie um |
| ⚠️ **Modelo já existe** (ao criar) | o código já está no catálogo | clone uma versão existente pela própria tela |
| ⚠️ **Campo já existe** (ao criar campo) | já há um campo com esse nome e tipo | use o campo existente pela busca |
| 🔄 **Versão desatualizada** | alguém salvou o recurso antes de você | recarregue a tela e refaça a alteração |
| ⏳ **Serviço indisponível** | o banco ou a API de escrita está fora do ar | aguarde e tente de novo: **o envio é seguro** para repetir |
| ❌ **Publicação recusada** (regra do sistema) | falta algo, como o indexador 1 no estrutural | ajuste o rascunho conforme a mensagem e publique de novo |

> ✅ **Repetir um envio é seguro.** Se a conexão cair no meio, clique de novo: o sistema não cria o mesmo modelo ou template duas vezes.

---

## 🧠 9. Regras que valem sempre

- 🔢 **Versão** é atribuída pelo sistema.
- 🔒 **Publicado é imutável.** Para mudar, clone.
- 🧩 **Template usado por um modelo publicado é imutável.** Para mudar, copie.
- 🔢 **Indexadores** vão de 1 a 5, sem repetição, e nunca aceitam vazio.
- 🏷️ **Um modelo publicado** precisa ter o template estrutural e o variável.
- 🟢 **Pode haver mais de uma versão ativa** do mesmo código. Não existe uma versão "vigente" única.

---

## 🆘 Se algo não funcionar

```mermaid
flowchart TD
    S["🆘 Algo não funciona"] --> Q1{"🖥️ A tela carrega?"}
    Q1 -- "Não" --> A1["🔌 Confirme que o portal está rodando<br/>em localhost:5173"]
    Q1 -- "Sim, mas a lista está vazia" --> A2["🔎 Limpe os filtros<br/>e confira a situação escolhida"]
    Q1 -- "Sim, mas erro ao salvar" --> Q2{"💬 Qual mensagem?"}
    Q2 -- "Indisponível" --> A3["⏳ Aguarde e repita:<br/>é seguro repetir"]
    Q2 -- "Alguém alterou" --> A4["🔄 Recarregue a tela"]
    Q2 -- "Regra de negócio" --> A5["📜 Leia o motivo na tela<br/>e corrija o rascunho"]
    A1 --> D["📖 Veja o 05 · Operação local"]
```

| Sintoma | Causa provável | Solução |
|---|---|---|
| Tela em branco ou "não conecta" | portal não está rodando | suba o portal (veja o [05 · Operação local](05-operacao-local.md)) |
| Lista de modelos não carrega | API de leitura (9080) fora do ar | suba a `gestao-comprovantesquery` |
| Salvar dá "indisponível" | API de escrita (9081) ou banco fora | suba a `gestao-comprovantescommand` e o PostgreSQL |
| Editei e perdi a alteração | outra pessoa salvou antes | recarregue e refaça (a tela avisa) |

---

## 📖 Glossário para o dia a dia

| Você lê… | Quer dizer… |
|---|---|
| `idModelo` | o código do modelo, ex.: `COMPPIX` |
| `versao` | o número da versão, ex.: `2` |
| Estrutural | template com indexadores |
| Variável | template com campos complementares |
| Indexador | posição 1 a 5 no estrutural |
| Clonar | criar nova versão a partir de outra |
| Publicar | tornar uma versão ativa e imutável |
| Vincular | ligar um template a um modelo |
