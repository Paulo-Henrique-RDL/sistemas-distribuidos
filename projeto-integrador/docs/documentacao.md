# Documentação do Projeto — Contas a Pagar e a Receber

**Disciplina:** Sistemas Distribuídos
**Etapas:** aplicação monolítica (entregue em 04/10/2026) e arquitetura de microsserviços (06/12/2026)
**Integrante:** Paulo Henrique Rodrigues de Lima

> Este documento acompanha as duas entregas. Na segunda, foram escritas as seções **9, 10, 13, 18 e 19**, que o enunciado reserva para a etapa de microsserviços, e as seções 3, 5, 11, 12, 14, 15, 16 e 17 ganharam uma parte sobre o que muda na versão distribuída.

---

## 1. Descrição do Problema

Organizações precisam controlar o dinheiro que têm a pagar e o que têm a receber. Sem esse controle, três problemas aparecem: contas vencem sem que ninguém perceba, recebimentos atrasam sem cobrança, e não há como saber quanto a empresa deve ou tem a receber em um período.

O controle em planilhas é frágil. Não há validação, o histórico se perde, duas pessoas editando ao mesmo tempo sobrescrevem o trabalho uma da outra, e não existe registro de quando cada lançamento foi feito ou alterado.

O sistema resolve isso centralizando o controle financeiro em uma aplicação com regras de negócio aplicadas de forma consistente, histórico preservado e consultas por período e situação.

## 2. Objetivos da Aplicação

- Cadastrar pessoas (clientes e fornecedores), categorias financeiras e formas de pagamento
- Lançar contas a pagar e contas a receber com todas as informações necessárias ao acompanhamento
- Registrar a quitação de uma conta, preservando data, valor e forma utilizada
- Consultar contas por período de vencimento e por situação
- Impedir operações inválidas, como quitar duas vezes a mesma conta
- Expor tudo por uma API REST, preparando a decomposição em microsserviços da segunda etapa

## 3. Descrição das Regras de Negócio

### Cadastros

| # | Regra | Resposta quando violada |
| --- | --- | --- |
| RN01 | O documento da pessoa (CPF ou CNPJ) é único | 409 Conflict |
| RN02 | O nome da categoria é único, ignorando maiúsculas | 409 Conflict |
| RN03 | O nome da forma de pagamento é único | 409 Conflict |
| RN04 | Pessoa com contas vinculadas não pode ser excluída | 409 Conflict |
| RN05 | Categoria com contas vinculadas não pode ser excluída | 409 Conflict |
| RN06 | Forma de pagamento já usada em quitação não pode ser excluída | 409 Conflict |

### Contas

| # | Regra | Resposta quando violada |
| --- | --- | --- |
| RN07 | O valor da conta deve ser maior que zero | 400 Bad Request |
| RN08 | A data de vencimento não pode ser anterior à de emissão | 400 Bad Request |
| RN09 | A conta nasce sempre na situação ABERTA | — |
| RN10 | Conta já quitada não pode ser quitada novamente | 409 Conflict |
| RN11 | Conta cancelada não pode ser quitada | 409 Conflict |
| RN12 | A data da quitação não pode ser anterior à emissão da conta | 409 Conflict |
| RN13 | Conta quitada não pode ser alterada nem excluída | 409 Conflict |
| RN14 | Conta cancelada não pode ser alterada | 409 Conflict |
| RN15 | Conta já cancelada não pode ser cancelada de novo | 409 Conflict |
| RN16 | Fornecedor, cliente, categoria e forma informados devem existir | 404 Not Found |

### A regra da situação VENCIDA

Das cinco situações previstas no enunciado, quatro são gravadas no banco: `ABERTA`, `PAGA`, `RECEBIDA` e `CANCELADA`. A quinta, `VENCIDA`, **é calculada no momento da leitura**: uma conta `ABERTA` cujo vencimento já passou é apresentada como `VENCIDA`.

A alternativa seria gravar `VENCIDA` por meio de uma rotina agendada que varresse a base todo dia. Foi descartada porque, se a rotina falhasse ou a aplicação ficasse parada, o banco passaria a mentir sobre a situação das contas. Calculando na leitura, o dado está sempre correto, sem depender de processo externo.

Nas consultas, o filtro é traduzido antes de chegar ao banco:

| Filtro pedido | O que é consultado |
| --- | --- |
| `situacao=VENCIDA` | situação ABERTA com vencimento anterior a hoje |
| `situacao=ABERTA` | situação ABERTA com vencimento de hoje em diante |

Assim as duas são disjuntas: nenhuma conta aparece nas duas listas, e a soma delas é o total de contas em aberto.

### O que muda nas regras na versão de microsserviços

| # | Regra | Resposta quando violada |
| --- | --- | --- |
| RN04–06 | **Substituídas por RN17.** Excluir pessoa, categoria ou forma de pagamento passa a ser uma **inativação**: o registro continua existindo com `ativo=false` (justificativa na seção 10) | 409 se já estiver inativo |
| RN17 | Pessoa, categoria ou forma de pagamento inativa não pode ser usada em **novo** lançamento ou quitação. Contas antigas que já apontavam para ela continuam válidas e editáveis | 409 Conflict |
| RN18 | A mesma `Idempotency-Key` não pode ser reaproveitada em outra operação ou em outra conta | 409 Conflict |
| RN19 | O cadastro precisa estar no ar para lançar ou quitar uma conta; consultar não depende dele | 503 Service Unavailable |

## 4. Requisitos Funcionais

| # | Requisito |
| --- | --- |
| RF01 | Cadastrar, consultar, alterar e excluir pessoas |
| RF02 | Cadastrar, consultar, alterar e excluir categorias financeiras |
| RF03 | Cadastrar, consultar, alterar e excluir formas de pagamento |
| RF04 | Cadastrar, consultar, alterar e excluir contas a pagar |
| RF05 | Cadastrar, consultar, alterar e excluir contas a receber |
| RF06 | Registrar o pagamento de uma conta a pagar |
| RF07 | Registrar o recebimento de uma conta a receber |
| RF08 | Cancelar uma conta em aberto |
| RF09 | Consultar contas por período de vencimento |
| RF10 | Consultar contas por situação |
| RF11 | Filtrar contas por pessoa e por categoria |
| RF12 | Paginar e ordenar os resultados das consultas |

## 5. Requisitos Não-Funcionais

| # | Requisito | Como foi atendido |
| --- | --- | --- |
| RNF01 | Interface exclusivamente REST, em JSON | Spring Web com `@RestController` |
| RNF02 | Validação de todos os dados de entrada | Bean Validation nos DTOs |
| RNF03 | Respostas de erro padronizadas | `TratadorDeErros` com `@RestControllerAdvice` |
| RNF04 | Precisão exata em valores monetários | `BigDecimal` e `NUMERIC(15,2)` |
| RNF05 | Persistência que sobrevive ao reinício | H2 em arquivo |
| RNF06 | Separação em camadas | pacotes `controlador`, `servico`, `repositorio`, `modelo` |
| RNF07 | Executável sem instalação prévia | Maven Wrapper e banco embutido |
| RNF08 | Rastreabilidade das contas no tempo | `dataCadastro` e `dataAtualizacao` automáticas |
| RNF09 | Consultas paginadas | `Pageable` do Spring Data |
| RNF10 | Cada serviço executável de forma independente | um projeto, um processo e uma porta por serviço |
| RNF11 | Autonomia sobre os dados | um banco H2 por serviço; esquema versionado com Flyway |
| RNF12 | Tolerância a falha parcial | limite de espera de 3 s, resposta 503 e relatório que degrada |
| RNF13 | Repetição segura de operações | cabeçalho `Idempotency-Key` na criação e na quitação |

## 6. Principais Funcionalidades

**Cadastros de apoio.** Pessoas identificadas por documento único, classificadas como cliente, fornecedor ou ambos — porque a mesma empresa pode ser fornecedora em uma conta e cliente em outra. Categorias e formas de pagamento seguem o mesmo padrão CRUD.

**Lançamento de contas.** Cada conta guarda descrição, número do documento, pessoa, categoria, valor, data de emissão, data de vencimento, observação e situação. Contas a pagar e a receber são entidades independentes.

**Quitação.** Operação explícita e separada do cadastro: `POST /{id}/pagar` ou `POST /{id}/receber`, informando data, valor efetivamente pago e forma utilizada. O valor quitado é guardado à parte do valor original, o que permite registrar divergências.

**Cancelamento.** Conta em aberto que não será mais paga ou recebida é cancelada, não excluída — o registro permanece para consulta.

**Consultas.** Filtros opcionais e combináveis por situação, período de vencimento, pessoa e categoria, com paginação e ordenação.

## 7. Modelo de Domínio

```mermaid
classDiagram
    class Pessoa {
        +Long id
        +String nome
        +String documento
        +TipoPessoa tipo
        +String email
        +String telefone
    }

    class Categoria {
        +Long id
        +String nome
        +String descricao
    }

    class FormaPagamento {
        +Long id
        +String nome
    }

    class ContaPagar {
        +Long id
        +String descricao
        +String numeroDocumento
        +BigDecimal valor
        +LocalDate dataEmissao
        +LocalDate dataVencimento
        +LocalDate dataPagamento
        +BigDecimal valorPago
        +Situacao situacao
        +String observacao
        +getSituacaoAtual() Situacao
        +registrarPagamento(data, valor, forma)
        +cancelar()
    }

    class ContaReceber {
        +Long id
        +String descricao
        +String numeroDocumento
        +BigDecimal valor
        +LocalDate dataEmissao
        +LocalDate dataVencimento
        +LocalDate dataRecebimento
        +BigDecimal valorRecebido
        +Situacao situacao
        +String observacao
        +getSituacaoAtual() Situacao
        +registrarRecebimento(data, valor, forma)
        +cancelar()
    }

    class Situacao {
        <<enumeration>>
        ABERTA
        PAGA
        RECEBIDA
        VENCIDA
        CANCELADA
    }

    class TipoPessoa {
        <<enumeration>>
        CLIENTE
        FORNECEDOR
        AMBOS
    }

    Pessoa "1" --> "*" ContaPagar : fornecedor
    Pessoa "1" --> "*" ContaReceber : cliente
    Categoria "1" --> "*" ContaPagar
    Categoria "1" --> "*" ContaReceber
    FormaPagamento "1" --> "*" ContaPagar : quitação
    FormaPagamento "1" --> "*" ContaReceber : quitação
    Pessoa --> TipoPessoa
    ContaPagar --> Situacao
    ContaReceber --> Situacao
```

### Decisão: duas entidades em vez de uma

`ContaPagar` e `ContaReceber` poderiam ser uma única entidade com um campo de tipo. Foram mantidas separadas porque a segunda etapa do projeto transforma cada uma em um microsserviço independente. Com tabelas separadas, esse corte não exige dividir dados nem reescrever consultas.

O custo é alguma duplicação de estrutura entre as duas, aceita conscientemente em troca da decomposição mais limpa.

## 8. Arquitetura Monolítica

Toda a aplicação é um único projeto, um único processo e um único banco. As funcionalidades são separadas por **camadas** e por **módulos de domínio**, não por processos.

```mermaid
flowchart TB
    Cliente["Cliente HTTP<br/>(curl, Postman, navegador)"]

    subgraph App["Aplicação monolítica — um processo, porta 8080"]
        direction TB
        C["Camada de Controladores<br/>PessoaControlador · CategoriaControlador<br/>FormaPagamentoControlador<br/>ContaPagarControlador · ContaReceberControlador"]
        S["Camada de Serviços<br/>regras de negócio e transações"]
        R["Camada de Repositórios<br/>interfaces Spring Data JPA"]
        E["Entidades JPA"]
        T["TratadorDeErros<br/>@RestControllerAdvice"]
    end

    DB[("Banco H2<br/>arquivo local")]

    Cliente -->|JSON| C
    C --> S
    S --> R
    R --> E
    E --> DB
    C -.exceções.-> T
    S -.exceções.-> T
    T -.resposta de erro.-> Cliente
```

**Fluxo de uma requisição:** o controlador recebe o JSON e valida o formato; o serviço aplica as regras de negócio dentro de uma transação; o repositório lê e grava; a resposta volta convertida em DTO. Qualquer exceção lançada no caminho é capturada pelo `TratadorDeErros`, que a transforma em resposta padronizada.

**Por que monolito nesta etapa:** uma chamada que envolve conta, pessoa e categoria acontece em memória, dentro de uma transação só. Não há rede entre as partes, não há falha parcial, e a consistência é garantida pelo banco. É o ponto de partida mais simples — e é justamente o que a segunda etapa vai colocar à prova.

## 9. Arquitetura de Microsserviços

A aplicação foi dividida em **quatro serviços independentes**. Cada um é um projeto Spring Boot próprio, roda em um processo próprio, em uma porta própria, e — com exceção do relatório — tem o próprio banco de dados, que nenhum outro serviço abre.

```mermaid
flowchart LR
    Cliente["Cliente HTTP<br/>(curl, Postman, navegador)"]

    subgraph CAD["cadastro-service · 8101"]
        CADAPI["API de pessoas,<br/>categorias e formas"]
    end
    subgraph CP["contas-pagar-service · 8102"]
        CPAPI["API de contas a pagar"]
    end
    subgraph CR["contas-receber-service · 8103"]
        CRAPI["API de contas a receber"]
    end
    subgraph REL["relatorio-service · 8104"]
        RELAPI["API de relatórios"]
    end

    DBCAD[("cadastro.mv.db<br/>pessoa · categoria<br/>forma_pagamento")]
    DBCP[("contas-pagar.mv.db<br/>conta_pagar<br/>requisicao_processada")]
    DBCR[("contas-receber.mv.db<br/>conta_receber<br/>requisicao_processada")]

    Cliente --> CADAPI
    Cliente --> CPAPI
    Cliente --> CRAPI
    Cliente --> RELAPI

    CPAPI -->|"REST: fornecedor, categoria, forma"| CADAPI
    CRAPI -->|"REST: cliente, categoria, forma"| CADAPI
    RELAPI -->|"REST: /totais"| CPAPI
    RELAPI -->|"REST: /totais"| CRAPI

    CADAPI --- DBCAD
    CPAPI --- DBCP
    CRAPI --- DBCR
```

| Serviço | Porta | Responsabilidade | Banco | Depende de |
| --- | --- | --- | --- | --- |
| `cadastro-service` | 8101 | Pessoas, categorias e formas de pagamento | `cadastro` | ninguém |
| `contas-pagar-service` | 8102 | Contas a pagar e registro do pagamento | `contas-pagar` | cadastro |
| `contas-receber-service` | 8103 | Contas a receber e registro do recebimento | `contas-receber` | cadastro |
| `relatorio-service` | 8104 | Resumo financeiro do período (saldos) | nenhum | contas a pagar e a receber |

**Organização interna.** Cada serviço mantém as camadas do monolito — `controlador`, `servico`, `repositorio`, `modelo`, `dto`, `excecao` — e ganha um pacote novo, `integracao`, onde ficam as únicas classes que fazem chamadas pela rede (`CadastroClient` nos serviços de contas, `ContasClient` no relatório). O resto do código não sabe que existe rede: o serviço de negócio chama um método Java e recebe um objeto ou uma exceção.

**O que foi reaproveitado do monolito.** As regras de negócio (RN07 a RN16), a derivação da situação `VENCIDA`, os DTOs, as validações, o formato de erro e o tratador de erros vieram do monolito praticamente sem alteração. A API de cada serviço mantém **as mesmas rotas e o mesmo JSON** do monolito: quem consumia `POST /api/contas-pagar` na porta 8080 passa a chamar a mesma rota na porta 8102 e recebe a mesma resposta.

**O que é duplicado de propósito.** `ErroResposta`, as exceções e o `TratadorDeErros` existem em cópias separadas em cada serviço. Uma biblioteca compartilhada evitaria a repetição, mas amarraria os serviços: mudar o formato de erro de um obrigaria a republicar todos. Algumas dezenas de linhas repetidas foram consideradas um custo menor que esse acoplamento.

## 10. Justificativa da Divisão dos Serviços

O enunciado sugere cinco serviços: pessoas, contas a pagar, contas a receber, categorias e relatórios. A divisão adotada segue a sugestão com **uma junção**: pessoas, categorias e formas de pagamento formam um único serviço de cadastros.

### Por que juntar os três cadastros

- **Mudam juntos e pelo mesmo motivo.** São tabelas de apoio, alteradas pela mesma pessoa (quem administra o cadastro), raramente e sem regras que envolvam as contas.
- **São consultados juntos.** Para lançar uma conta, o serviço de contas precisa confirmar a pessoa *e* a categoria. Com três serviços separados, seriam três chamadas de rede e três pontos de falha para uma única operação.
- **Não têm regra de negócio entre si nem com as contas.** Separá-los não traria independência real: só mais processos para ligar, monitorar e manter.

Separar um serviço só se justifica quando ele precisa evoluir, escalar ou falhar de forma independente. Nenhum dos três cadastros tem esse motivo sozinho.

### Por que contas a pagar e contas a receber são serviços diferentes

São os dois núcleos do sistema e têm motivos reais para estarem separados: regras próprias (pagamento × recebimento, situação `PAGA` × `RECEBIDA`), volumes diferentes e equipes que, numa empresa, costumam ser diferentes (quem paga fornecedores não é quem cobra clientes). O monolito já tinha sido modelado com essa divisão em mente — duas entidades e duas tabelas, em vez de uma tabela com campo de tipo —, então o corte não exigiu separar dados que estavam misturados.

### Por que o relatório é um serviço à parte

O relatório só lê. Ele cruza dados de contas a pagar e de contas a receber, que agora estão em bancos diferentes, e precisa de um lugar para fazer essa junção. Deixá-lo dentro de um dos serviços de contas faria esse serviço depender do outro. Como serviço próprio, ele:

- não é dono de nenhum dado e por isso **não tem banco**;
- pode ficar fora do ar sem afetar nenhum lançamento;
- pode **degradar** quando um dos lados cai, devolvendo o que conseguiu (seção 14).

### A direção das dependências

```
relatorio-service ──► contas-pagar-service ──► cadastro-service
                  └─► contas-receber-service ─┘
```

As setas apontam sempre para baixo e não há ciclo. O cadastro não conhece ninguém; as contas conhecem só o cadastro; o relatório conhece só as contas. Isso permite ligar os serviços de baixo para cima e garante que a queda de um serviço afete apenas quem está acima dele.

### Consequência da divisão: excluir virou inativar

No monolito, a regra RN04 impedia excluir uma pessoa com contas vinculadas — bastava consultar as tabelas de conta no mesmo banco. Na versão distribuída, o cadastro não enxerga essas tabelas. Havia duas saídas:

| Alternativa | Problema |
| --- | --- |
| O cadastro pergunta aos dois serviços de contas antes de excluir | Cria um **ciclo** (contas → cadastro → contas) e faz a exclusão falhar sempre que um serviço de contas estiver fora do ar |
| **A exclusão vira inativação** (adotada) | O registro continua existindo com `ativo=false`; contas antigas continuam válidas; os serviços de contas recusam **novos** lançamentos para quem está inativo |

A segunda preserva o histórico — que era o objetivo da RN04 — sem criar dependência nova. As regras RN04 a RN06 passam a ser cumpridas por RN17 (seção 3).

## 11. Descrição das APIs

Base: `http://localhost:8080`. Todo corpo é JSON (`Content-Type: application/json`).

### Pessoas — `/api/pessoas`

| Método | Rota | Descrição | Respostas |
| --- | --- | --- | --- |
| POST | `/api/pessoas` | Cadastra | 201, 400, 409 |
| GET | `/api/pessoas?nome=&page=&size=` | Lista paginada, filtro opcional por nome | 200 |
| GET | `/api/pessoas/{id}` | Busca por id | 200, 404 |
| PUT | `/api/pessoas/{id}` | Atualiza | 200, 400, 404, 409 |
| DELETE | `/api/pessoas/{id}` | Exclui | 204, 404, 409 |

```json
// POST /api/pessoas
{
  "nome": "Papelaria Central Ltda",
  "documento": "12.345.678/0001-90",
  "tipo": "FORNECEDOR",
  "email": "contato@papelaria.com.br",
  "telefone": "64 3333-1000"
}
```

`nome`, `documento` e `tipo` são obrigatórios. `tipo` aceita `CLIENTE`, `FORNECEDOR` ou `AMBOS`.

### Categorias — `/api/categorias`

Mesmas cinco operações. Corpo: `nome` (obrigatório, único) e `descricao`.

### Formas de pagamento — `/api/formas-pagamento`

Mesmas cinco operações. Corpo: `nome` (obrigatório, único).

### Contas a pagar — `/api/contas-pagar`

| Método | Rota | Descrição | Respostas |
| --- | --- | --- | --- |
| POST | `/api/contas-pagar` | Lança uma conta | 201, 400, 404 |
| GET | `/api/contas-pagar` | Consulta com filtros | 200, 400, 409 |
| GET | `/api/contas-pagar/{id}` | Busca por id | 200, 404 |
| PUT | `/api/contas-pagar/{id}` | Atualiza | 200, 400, 404, 409 |
| POST | `/api/contas-pagar/{id}/pagar` | **Registra o pagamento** | 200, 400, 404, 409 |
| POST | `/api/contas-pagar/{id}/cancelar` | Cancela | 200, 404, 409 |
| DELETE | `/api/contas-pagar/{id}` | Exclui | 204, 404, 409 |

```json
// POST /api/contas-pagar
{
  "descricao": "Compra de papel A4",
  "numeroDocumento": "NF-1001",
  "fornecedorId": 1,
  "categoriaId": 1,
  "valor": 450.00,
  "dataEmissao": "2026-10-01",
  "dataVencimento": "2026-11-10",
  "observacao": "Pedido mensal"
}
```

```json
// POST /api/contas-pagar/1/pagar
{
  "dataPagamento": "2026-10-20",
  "valorPago": 450.00,
  "formaPagamentoId": 1
}
```

**Parâmetros de consulta**, todos opcionais e combináveis:

| Parâmetro | Exemplo | Efeito |
| --- | --- | --- |
| `situacao` | `ABERTA`, `PAGA`, `VENCIDA`, `CANCELADA` | filtra pela situação |
| `de` | `2026-10-01` | vencimento a partir da data |
| `ate` | `2026-10-31` | vencimento até a data |
| `fornecedorId` | `3` | filtra pelo fornecedor |
| `categoriaId` | `2` | filtra pela categoria |
| `page`, `size`, `sort` | `0`, `20`, `valor,desc` | paginação e ordenação |

### Contas a receber — `/api/contas-receber`

Idêntica à anterior, com `clienteId` no lugar de `fornecedorId` e `POST /{id}/receber` no lugar de `/pagar`:

```json
// POST /api/contas-receber/1/receber
{
  "dataRecebimento": "2026-10-20",
  "valorRecebido": 1250.00,
  "formaRecebimentoId": 1
}
```

A situação `PAGA` não se aplica a contas a receber, nem `RECEBIDA` a contas a pagar: filtrar por elas devolve 409 com explicação.

### Formato das respostas de erro

Toda falha devolve o mesmo formato:

```json
{
  "momento": "2026-10-06T22:12:33.77",
  "status": 400,
  "erro": "Bad Request",
  "mensagem": "Dados invalidos. Verifique os campos informados.",
  "caminho": "/api/pessoas",
  "campos": [
    { "campo": "nome", "mensagem": "O nome e obrigatorio" },
    { "campo": "email", "mensagem": "E-mail invalido" }
  ]
}
```

`campos` aparece apenas em erros de validação.

### Na versão de microsserviços

As rotas e os corpos são **os mesmos** descritos acima. O que muda é o endereço de cada recurso:

| Recurso | Serviço | Base |
| --- | --- | --- |
| `/api/pessoas`, `/api/categorias`, `/api/formas-pagamento` | cadastro-service | `http://localhost:8101` |
| `/api/contas-pagar` | contas-pagar-service | `http://localhost:8102` |
| `/api/contas-receber` | contas-receber-service | `http://localhost:8103` |
| `/api/relatorios` | relatorio-service | `http://localhost:8104` |

Além disso:

**Campo `ativo`.** Pessoas, categorias e formas de pagamento passam a responder com `"ativo": true|false`. `DELETE` inativa o registro (204) em vez de apagá-lo; um `GET` posterior continua respondendo 200, com `ativo=false`.

**Cabeçalho `Idempotency-Key` (opcional).** Aceito em `POST /api/contas-pagar`, `POST /api/contas-pagar/{id}/pagar` e nas rotas equivalentes de contas a receber.

| Situação | Resposta |
| --- | --- |
| Primeira chamada com a chave | a de sempre (201 ao criar, 200 ao quitar) |
| Mesma chave, mesma operação, de novo | **200** com a mesma conta e o cabeçalho `Idempotency-Replayed: true`; nada é executado de novo |
| Mesma chave em outra operação ou outra conta | 409 |
| Chave vazia ou com mais de 100 caracteres | 400 |
| Sem a chave | comportamento do monolito (quitar de novo dá 409; criar de novo cria outra conta) |

```sh
curl -X POST http://localhost:8102/api/contas-pagar \
  -H "Idempotency-Key: energia-2026-12" \
  -H "Content-Type: application/json" \
  -d '{"descricao":"Energia eletrica - dezembro","fornecedorId":2,"categoriaId":2,
       "valor":845.10,"dataEmissao":"2026-12-01","dataVencimento":"2027-01-10"}'
```

**Totais — `GET /api/contas-pagar/totais?de=&ate=`** (e `/api/contas-receber/totais`). Quantidade e valor por situação no período de vencimento, mais `totalEmAberto`, `totalVencido` e `totalQuitado`. É o endpoint que o serviço de relatórios consome. 400 se `ate` for anterior a `de`.

**Resumo financeiro — `GET /api/relatorios/resumo?de=&ate=`**

| Campo | Significado |
| --- | --- |
| `contasPagar`, `contasReceber` | os totais de cada serviço |
| `saldoRealizado` | total recebido − total pago |
| `saldoPrevisto` | (a receber em aberto + vencido) − (a pagar em aberto + vencido) |
| `completo` | `false` se algum serviço de contas não respondeu |
| `indisponiveis` | nomes dos serviços que não responderam |

Respostas: 200 (completo ou parcial), 400 (período inválido), 503 (nenhum serviço de contas respondeu).

## 12. Estratégia de Persistência

**Banco H2 em arquivo**, gravado em `monolito/dados/contas.mv.db`. A escolha equilibra duas necessidades: não exigir instalação de SGBD para executar o projeto, e manter os dados entre reinicializações — o que um banco em memória não faria.

**Mapeamento objeto-relacional** com Spring Data JPA sobre Hibernate. As tabelas são geradas a partir das entidades (`ddl-auto=update`). O arquivo `scripts/schema.sql` documenta a mesma estrutura em SQL, para quem precisar criar o banco em outro SGBD.

**Decisões relevantes:**

- **`BigDecimal` para valores**, mapeado como `NUMERIC(15,2)`. Ponto flutuante acumula erro de arredondamento, inaceitável em soma de valores financeiros.
- **Relacionamentos `LAZY`** por padrão, com `@EntityGraph` nas consultas de listagem. Sem isso, cada linha de uma página dispararia consultas adicionais ao montar a resposta — o problema conhecido como N+1.
- **`open-in-view=false`**. Com o padrão ligado, a sessão do banco fica aberta durante a renderização da resposta, mascarando acessos tardios e segurando conexões. Desligado, qualquer acesso fora da transação falha no desenvolvimento, em vez de virar lentidão em produção.
- **Conversão para DTO dentro da transação**, no serviço. Entidades JPA nunca são serializadas diretamente.

**Diagrama de Entidade e Relacionamento:**

```mermaid
erDiagram
    PESSOA {
        bigint id PK
        varchar nome
        varchar documento UK
        varchar tipo
        varchar email
        varchar telefone
    }
    CATEGORIA {
        bigint id PK
        varchar nome UK
        varchar descricao
    }
    FORMA_PAGAMENTO {
        bigint id PK
        varchar nome UK
    }
    CONTA_PAGAR {
        bigint id PK
        varchar descricao
        varchar numero_documento
        bigint fornecedor_id FK
        bigint categoria_id FK
        numeric valor
        date data_emissao
        date data_vencimento
        date data_pagamento
        numeric valor_pago
        bigint forma_pagamento_id FK
        varchar situacao
        varchar observacao
        timestamp data_cadastro
        timestamp data_atualizacao
    }
    CONTA_RECEBER {
        bigint id PK
        varchar descricao
        varchar numero_documento
        bigint cliente_id FK
        bigint categoria_id FK
        numeric valor
        date data_emissao
        date data_vencimento
        date data_recebimento
        numeric valor_recebido
        bigint forma_recebimento_id FK
        varchar situacao
        varchar observacao
        timestamp data_cadastro
        timestamp data_atualizacao
    }

    PESSOA ||--o{ CONTA_PAGAR : "é fornecedor de"
    PESSOA ||--o{ CONTA_RECEBER : "é cliente de"
    CATEGORIA ||--o{ CONTA_PAGAR : classifica
    CATEGORIA ||--o{ CONTA_RECEBER : classifica
    FORMA_PAGAMENTO ||--o{ CONTA_PAGAR : "quita"
    FORMA_PAGAMENTO ||--o{ CONTA_RECEBER : "quita"
```

### Na versão de microsserviços: um banco por serviço

Cada serviço tem o **próprio arquivo H2**, em `microsservicos/<serviço>/dados/`, e nenhum serviço abre o banco de outro. Quem precisa de um dado alheio pergunta ao dono pela API.

| Serviço | Arquivo | Tabelas |
| --- | --- | --- |
| cadastro-service | `dados/cadastro.mv.db` | `pessoa`, `categoria`, `forma_pagamento` |
| contas-pagar-service | `dados/contas-pagar.mv.db` | `conta_pagar`, `requisicao_processada` |
| contas-receber-service | `dados/contas-receber.mv.db` | `conta_receber`, `requisicao_processada` |
| relatorio-service | — | — |

**Esquema versionado com Flyway.** No monolito, o Hibernate criava as tabelas (`ddl-auto=update`). Aqui, cada serviço traz scripts SQL numerados que o Flyway executa ao subir: `db/migration/V1__...` cria as tabelas e `db/dados/V2__...` carrega os dados de exemplo. O Flyway registra o que já executou, então reiniciar não duplica dados. O Hibernate fica só em `ddl-auto=validate`: confere se as entidades batem com as tabelas e se recusa a subir se não baterem. Esses scripts são os **arquivos de criação e configuração do banco** pedidos nas entregas.

**Sem chave estrangeira entre serviços.** A tabela `conta_pagar` guarda `fornecedor_id`, mas não pode ter `FOREIGN KEY` para `pessoa`: a tabela está em outro banco, que este não enxerga. A existência do fornecedor é garantida pela chamada ao cadastro **antes** de gravar.

**Cópia do nome no lançamento.** Além do id, a conta guarda o nome do fornecedor, da categoria e da forma de pagamento (`fornecedor_nome`, `categoria_nome`, `forma_pagamento_nome`). Dois motivos:

1. **Autonomia:** consultar e listar contas não depende do cadastro estar no ar.
2. **Histórico:** a conta registra com quem a obrigação foi assumida. Se o cadastro for renomeado depois, a conta antiga mantém o nome original, como uma nota fiscal emitida não muda.

O custo é que o nome na conta pode ficar diferente do cadastro atual. Para dados de histórico financeiro, isso é o comportamento desejado.

**Requisições processadas.** A tabela `requisicao_processada` guarda cada `Idempotency-Key` já executada, com a operação e o id da conta. A chave é a chave primária: duas repetições simultâneas não conseguem gravar a mesma chave, e a segunda é desfeita por inteiro, conta incluída.

**DER de cada serviço:**

```mermaid
erDiagram
    PESSOA {
        bigint id PK
        varchar nome
        varchar documento UK
        varchar tipo
        varchar email
        varchar telefone
        boolean ativo
    }
    CATEGORIA {
        bigint id PK
        varchar nome UK
        varchar descricao
        boolean ativo
    }
    FORMA_PAGAMENTO {
        bigint id PK
        varchar nome UK
        boolean ativo
    }
```

*cadastro-service — três tabelas sem relação entre si.*

```mermaid
erDiagram
    CONTA_PAGAR {
        bigint id PK
        varchar descricao
        varchar numero_documento
        bigint fornecedor_id "id no cadastro-service"
        varchar fornecedor_nome "cópia no lançamento"
        bigint categoria_id "id no cadastro-service"
        varchar categoria_nome "cópia no lançamento"
        numeric valor
        date data_emissao
        date data_vencimento
        date data_pagamento
        numeric valor_pago
        bigint forma_pagamento_id "id no cadastro-service"
        varchar forma_pagamento_nome "cópia na quitação"
        varchar situacao
        varchar observacao
        timestamp data_cadastro
        timestamp data_atualizacao
    }
    REQUISICAO_PROCESSADA {
        varchar chave PK "Idempotency-Key"
        varchar operacao "CRIAR ou PAGAR"
        bigint conta_id
        timestamp data_registro
    }
    CONTA_PAGAR ||--o{ REQUISICAO_PROCESSADA : "registrada por"
```

*contas-pagar-service. O contas-receber-service é o espelho: `conta_receber` com `cliente_*`, `data_recebimento`, `valor_recebido` e `forma_recebimento_*`.*

`REQUISICAO_PROCESSADA` aponta para a conta, mas sem chave estrangeira declarada: o registro deve continuar existindo se a conta for excluída, para que a chave não possa ser reaproveitada.

## 13. Forma de Comunicação entre os Serviços

### Mecanismo escolhido: REST síncrono

Os serviços conversam por **HTTP com JSON**, de forma síncrona: quem chama espera a resposta. A chamada é feita com o `RestClient` do Spring, o cliente HTTP recomendado desde o Spring 6.1 (o `RestTemplate` está em modo de manutenção).

**Por que síncrono, e não eventos ou filas.** As duas conversas do sistema são perguntas que precisam de resposta antes de continuar:

- ao lançar uma conta: *esse fornecedor existe e está ativo? qual o nome dele?* — sem a resposta, não há como aceitar ou recusar o lançamento;
- ao montar o relatório: *quais são os totais do período?* — sem a resposta, não há relatório.

Mensageria resolve outro tipo de problema: avisar que algo aconteceu sem esperar resposta, ou desacoplar no tempo quem produz e quem consome. Usá-la aqui exigiria um broker (RabbitMQ, Kafka) a mais para instalar e operar, e transformaria uma pergunta simples em um fluxo de pedido e resposta assíncrono. Seria complexidade sem problema correspondente.

### Quem chama quem

```mermaid
flowchart TB
    subgraph Contas["Serviços de contas"]
        CP["contas-pagar-service<br/><i>CadastroClient</i>"]
        CR["contas-receber-service<br/><i>CadastroClient</i>"]
    end
    REL["relatorio-service<br/><i>ContasClient ×2</i>"]
    CAD["cadastro-service"]

    CP -->|"GET /api/pessoas/{id}<br/>GET /api/categorias/{id}<br/>GET /api/formas-pagamento/{id}"| CAD
    CR -->|"GET /api/pessoas/{id}<br/>GET /api/categorias/{id}<br/>GET /api/formas-pagamento/{id}"| CAD
    REL -->|"GET /api/contas-pagar/totais"| CP
    REL -->|"GET /api/contas-receber/totais"| CR
```

| Quem chama | Quando | O que pergunta | Classe |
| --- | --- | --- | --- |
| contas a pagar / a receber | ao criar e ao alterar uma conta | pessoa e categoria (existem? estão ativas? nome?) | `CadastroClient` |
| contas a pagar / a receber | ao registrar a quitação | forma de pagamento | `CadastroClient` |
| relatório | ao montar o resumo | totais do período | `ContasClient` |

Consultar uma conta, listar contas, cancelar e excluir **não fazem nenhuma chamada de rede**: tudo o que essas operações precisam está no banco do próprio serviço.

### Como um serviço encontra o outro

Pelo endereço configurado no `application.properties` de quem chama:

```properties
servicos.cadastro.url=http://localhost:8101
servicos.timeout-segundos=3
```

O endereço nunca aparece no código. Trocar de ambiente — outra máquina, outra porta, um contêiner — é trocar uma linha de configuração.

Um **serviço de descoberta** (Eureka, Consul) foi considerado e deixado de fora. Ele resolve o problema de endereços que mudam sozinhos: várias instâncias de um serviço subindo e caindo, cada uma numa porta. Com quatro serviços de endereço fixo, ele seria um quinto processo para manter no ar, sem problema a resolver. Como toda chamada de rede está isolada nas classes do pacote `integracao`, adotá-lo depois exige mudar só essas classes.

### O que acontece em cada tipo de resposta

O `CadastroClient` distingue os dois jeitos de uma chamada dar errado, porque eles significam coisas diferentes:

| O que aconteceu do outro lado | O que este serviço responde | Por quê |
| --- | --- | --- |
| 200 com os dados | segue a operação | — |
| 404 — o registro não existe | **404**, com a mensagem do recurso | o erro é de quem chamou: pediu algo que não existe |
| conexão recusada (serviço desligado) | **503** | indisponibilidade, não erro do cliente |
| tempo de espera esgotado (3 s) | **503** | idem |
| 5xx — o outro serviço falhou | **503** | idem |

### As perguntas do enunciado

| Pergunta (enunciado, seção 6) | Resposta neste projeto |
| --- | --- |
| O que acontece quando um serviço está indisponível? | Quem depende dele responde **503** com o nome do serviço que falhou, sem gravar nada pela metade. Operações que não dependem dele continuam funcionando. O relatório devolve resultado parcial. |
| Como um serviço identifica outro serviço? | Por endereço em configuração (`servicos.*.url`), nunca no código. |
| Como tratar falhas de comunicação? | Exceção própria (`ServicoIndisponivelException`) convertida em 503 pelo `TratadorDeErros`; o detalhe técnico vai para o log. |
| Como evitar que uma falha se propague? | **Limite de espera** de 3 segundos em toda chamada: um serviço travado não prende as threads de quem o chama. Chamadas de rede **antes** de gravar, para a falha não deixar dado incompleto. Leituras sem chamada de rede. |
| Como garantir que uma operação não seja executada em duplicidade? | Cabeçalho **`Idempotency-Key`** na criação e na quitação (seção 14), além da regra de negócio que já impedia quitar duas vezes. |
| Como acompanhar uma requisição que percorre vários serviços? | Cada serviço registra no log a dependência que falhou e o endereço da requisição. Um identificador de correlação propagado entre os serviços (por exemplo, com Micrometer Tracing) seria o passo seguinte; não foi implementado nesta versão. |
| Como manter a consistência dos dados? | Cada operação grava em **um único banco**, dentro de uma transação local. Os dados de outro serviço são consultados antes e copiados (o nome) no momento do lançamento. Nenhuma operação precisa gravar em dois bancos — ver seção 18. |

## 14. Tratamento de Falhas

Todo erro passa por uma classe única, `TratadorDeErros`, anotada com `@RestControllerAdvice`. Sem ela, cada método precisaria do próprio `try/catch` e as respostas sairiam em formatos diferentes.

| Situação | Exceção | Status | Significado |
| --- | --- | --- | --- |
| Id inexistente | `RecursoNaoEncontradoException` | **404** | o recurso não existe |
| Operação proibida pelo estado atual | `RegraDeNegocioException` | **409** | o dado está certo, mas conflita com a situação |
| Campo inválido ou faltando | `MethodArgumentNotValidException` | **400** | corrija e tente de novo |
| JSON malformado ou enum inexistente | `HttpMessageNotReadableException` | **400** | corpo ilegível |
| Parâmetro de URL com tipo errado | `MethodArgumentTypeMismatchException` | **400** | ex.: `?de=ontem` |
| Restrição do banco violada | `DataIntegrityViolationException` | **409** | duplicidade ou vínculo |
| Qualquer falha não prevista | `Exception` | **500** | erro interno |

### Por que separar 400 de 409

É a distinção mais importante do tratamento de erros deste projeto. **400** significa que a requisição está malformada e o cliente deve corrigir o dado antes de repetir. **409** significa que a requisição está correta, mas conflita com o estado atual do recurso — repetir o mesmo envio não vai adiantar.

Tentar pagar uma conta já paga é o exemplo claro: o JSON está perfeito, os valores são válidos. O que impede é a conta já estar quitada. Responder 400 nesse caso levaria o cliente a procurar um erro de digitação que não existe.

### Validação devolve todos os erros de uma vez

A resposta 400 lista **todos** os campos reprovados, não apenas o primeiro. Evita o vai e vem de corrigir um erro por requisição.

### Erros inesperados não vazam detalhes

Uma exceção não prevista responde com mensagem genérica, enquanto a exceção completa vai para o log do servidor. Expor stack trace em resposta de API entrega detalhes internos a quem não deveria vê-los.

### Rede de segurança no banco

As regras de unicidade são verificadas no serviço antes da gravação, mas as restrições também existem no banco. Em acesso concorrente, duas requisições podem passar pela validação no mesmo instante e só o banco barrar a segunda — que é capturada e convertida em 409.

### Na versão de microsserviços

Os quatro serviços mantêm o mesmo `TratadorDeErros` e o mesmo formato de resposta. Surgem três situações novas, todas ligadas à rede.

| Situação | Exceção | Status | Significado |
| --- | --- | --- | --- |
| Serviço de que este depende não respondeu | `ServicoIndisponivelException` | **503** | indisponibilidade temporária; tentar de novo pode funcionar |
| Cabeçalho `Idempotency-Key` inválido | `RequisicaoInvalidaException` | **400** | corrija o cabeçalho |
| Período com data final antes da inicial (totais e relatório) | `RequisicaoInvalidaException` | **400** | corrija o período |

**Por que 503, e não 500.** 500 significa defeito no próprio serviço. Quando o cadastro está fora do ar, o serviço de contas não tem defeito nenhum: depende de algo que está temporariamente indisponível. O 503 comunica exatamente isso, e a mensagem diz qual serviço falhou:

```json
{
  "status": 503,
  "erro": "Service Unavailable",
  "mensagem": "O servico cadastro-service nao respondeu. Tente novamente em instantes.",
  "caminho": "/api/contas-pagar"
}
```

**Limite de espera.** Toda chamada entre serviços desiste depois de **3 segundos**, tanto para conectar quanto para ler a resposta. Sem esse limite, um serviço travado (não desligado, mas lento) prenderia cada requisição de quem o chama; as threads do servidor se esgotariam e o serviço que chama pararia também. É assim que uma falha se espalha por um sistema distribuído, e o limite de espera interrompe essa corrente.

**Rede antes, banco depois.** Os serviços de contas consultam o cadastro **antes** de gravar qualquer coisa. Se a chamada falhar, nada foi escrito e não há o que desfazer. As regras locais (conta já quitada, cancelada, data retroativa) são verificadas antes da chamada de rede: não faz sentido perguntar ao cadastro sobre uma conta que já seria recusada.

**Degradação do relatório.** Se um dos serviços de contas não responde, o relatório **não falha**: devolve 200 com o lado que respondeu, `completo=false`, a lista `indisponiveis` e os saldos nulos — um saldo calculado com um lado só seria um número errado apresentado como certo. Só quando os dois lados falham a resposta é 503.

**Operações repetidas.** Pela rede, o cliente pode não receber a resposta de uma operação que deu certo e repetir a chamada. O cabeçalho `Idempotency-Key` torna isso seguro: a segunda chamada com a mesma chave não executa nada e devolve o resultado da primeira. A chave é gravada na mesma transação da conta — ou as duas ficam gravadas, ou nenhuma.

## 15. Procedimentos para Executar a Aplicação

**Pré-requisito:** JDK 21 ou superior. Nada mais precisa ser instalado.

```sh
cd monolito
./mvnw spring-boot:run      # no Windows: mvnw spring-boot:run
```

A aplicação sobe em `http://localhost:8080` e cria o banco na primeira execução.

**Console do banco:** `http://localhost:8080/h2-console`, com JDBC URL `jdbc:h2:file:./dados/contas`, usuário `sa` e senha em branco.

**Testes:** `./mvnw test`

**Dados de exemplo:** aplique `scripts/carga-exemplo.sql` pelo console do banco.

**Recomeçar do zero:** pare a aplicação e apague a pasta `monolito/dados`.

O passo a passo completo, com exemplos de chamada, está no [README](../README.md).

### Versão de microsserviços

**Pré-requisito:** o mesmo, JDK 21 ou superior.

Cada serviço é ligado em um terminal próprio, a partir da pasta `microsservicos`, **nesta ordem** — cada um depende dos anteriores:

```sh
cd microsservicos
./mvnw -f cadastro-service spring-boot:run         # terminal 1, porta 8101
./mvnw -f contas-pagar-service spring-boot:run     # terminal 2, porta 8102
./mvnw -f contas-receber-service spring-boot:run   # terminal 3, porta 8103
./mvnw -f relatorio-service spring-boot:run        # terminal 4, porta 8104
```

No Windows, com PowerShell ou Prompt de Comando, use `mvnw` em vez de `./mvnw`.

Na primeira execução, o Flyway cria os bancos e carrega os dados de exemplo — o log de cada serviço mostra `Successfully applied 2 migrations`.

**Conferir se tudo está no ar:** `http://localhost:8101/actuator/health` (e 8102, 8103, 8104) deve responder `{"status":"UP"}`.

**Console de cada banco:** `http://localhost:<porta>/h2-console`, usuário `sa`, senha em branco, com a JDBC URL:

| Serviço | JDBC URL |
| --- | --- |
| cadastro | `jdbc:h2:file:./dados/cadastro;AUTO_SERVER=TRUE` |
| contas a pagar | `jdbc:h2:file:./dados/contas-pagar;AUTO_SERVER=TRUE` |
| contas a receber | `jdbc:h2:file:./dados/contas-receber;AUTO_SERVER=TRUE` |

**Testes de um serviço:** `./mvnw -f contas-pagar-service test`. Os testes não precisam de nenhum serviço ligado.

**Recomeçar do zero:** pare os serviços e apague as pastas `dados` de cada um.

## 16. Testes Realizados

São **32 testes automatizados**, executados com `./mvnw test`. A saída completa está em [`evidencias/05-saida-dos-testes.txt`](evidencias/05-saida-dos-testes.txt).

| Classe | Testes | Tipo |
| --- | --- | --- |
| `SituacaoDerivadaTest` | 5 | unidade, regra de negócio |
| `ContaPagarControladorTest` | 14 | integração: endpoint, banco e regras |
| `ContaReceberControladorTest` | 6 | integração |
| `PessoaControladorTest` | 6 | integração |
| `MonolitoApplicationTests` | 1 | carga do contexto |

### Cenários cobertos

| Cenário | Dados | Resultado esperado | Obtido |
| --- | --- | --- | --- |
| Criar conta válida | fornecedor e categoria existentes, valor 500 | 201, situação ABERTA | ✔ |
| Valor zero e descrição vazia | valor 0, descrição "" | 400 com lista de campos | ✔ |
| Vencimento anterior à emissão | emissão 10/10, vencimento 01/10 | 400 | ✔ |
| Fornecedor inexistente | `fornecedorId` 99999 | 404 | ✔ |
| Buscar id inexistente | id 99999 | 404 | ✔ |
| Registrar pagamento | conta aberta, forma válida | 200, situação PAGA | ✔ |
| **Pagar a mesma conta duas vezes** | mesma requisição repetida | 409 | ✔ |
| **Receber a mesma conta duas vezes** | mesma requisição repetida | 409 | ✔ |
| Alterar conta já paga | PUT após quitação | 409 | ✔ |
| Excluir conta já paga | DELETE após quitação | 409, conta permanece | ✔ |
| Excluir conta aberta | DELETE em conta ABERTA | 204, depois 404 | ✔ |
| Cancelar conta duas vezes | POST /cancelar repetido | 200, depois 409 | ✔ |
| Pagamento anterior à emissão | pagamento em data retroativa | 409 | ✔ |
| Recebimento anterior à emissão | idem em conta a receber | 409 | ✔ |
| Consulta por situação PAGA | duas contas, uma quitada | só a quitada | ✔ |
| Consulta por situação RECEBIDA | duas contas, uma recebida | só a recebida | ✔ |
| Consulta por período | intervalo com e sem contas | 1 e 0 resultados | ✔ |
| Data inválida na URL | `?de=ontem` | 400 | ✔ |
| Situação PAGA em conta a receber | filtro incompatível | 409 explicativo | ✔ |
| Documento de pessoa duplicado | mesmo CNPJ duas vezes | 409 | ✔ |
| Nome vazio e e-mail inválido | ambos na mesma requisição | 400 com 2 campos | ✔ |
| Tipo de pessoa inexistente | `"tipo":"SOCIO"` | 400 | ✔ |
| Excluir pessoa com conta vinculada | pessoa com conta lançada | 409, pessoa permanece | ✔ |
| Ciclo completo de pessoa | criar, buscar, alterar, excluir | 201, 200, 200, 204 | ✔ |
| Situação VENCIDA derivada | conta aberta vencida ontem | VENCIDA na leitura, ABERTA no banco | ✔ |
| Conta que vence hoje | vencimento = hoje | continua ABERTA | ✔ |
| Conta paga vencida | paga, vencimento antigo | permanece PAGA | ✔ |

### Testes manuais com a aplicação em execução

Além dos automatizados, a aplicação foi exercitada pela API com 23 cenários, cujas saídas estão em [`evidencias/`](evidencias/):

- `01-fluxo-contas-pagar.txt` — cadastros e criação de contas
- `02-quitacao-e-consultas.txt` — pagamento, operações duplicadas e consultas por período e situação
- `03-contas-receber-e-cancelamento.txt` — recebimento, cancelamento e regras de integridade
- `04-persistencia-apos-reinicio.txt` — **prova de que os dados sobrevivem ao reinício**

### Testes da versão de microsserviços

São **90 testes automatizados**, distribuídos pelos quatro serviços. A saída completa está em [`evidencias/microsservicos/05-saida-dos-testes.txt`](evidencias/microsservicos/05-saida-dos-testes.txt).

| Serviço | Classe | Testes | O que cobre |
| --- | --- | --- | --- |
| cadastro | `PessoaControladorTest` | 8 | CRUD, duplicidade, validação, inativação |
| cadastro | `CategoriaEFormaControladorTest` | 3 | duplicidade ignorando maiúsculas, inativação |
| contas a pagar | `ContaPagarControladorTest` | 16 | os cenários do monolito, com o cadastro simulado |
| contas a pagar | `DistribuicaoTest` | 12 | indisponibilidade, inativos, idempotência, totais |
| contas a pagar | `CadastroClientTest` | 5 | **comunicação real por HTTP**: 200, 404, 500, tempo esgotado, serviço desligado |
| contas a pagar | `SituacaoDerivadaTest` | 4 | unidade, situação VENCIDA |
| contas a receber | as mesmas quatro classes | 37 | espelho de contas a pagar |
| relatório | `RelatorioControladorTest` | 5 | relatório completo, parcial, 503, período inválido |

**Como os serviços são testados isoladamente.** Nos testes dos serviços de contas, o `CadastroClient` é substituído por um *mock* (`@MockitoBean`), que responde como o cadastro responderia — ou lança a exceção de indisponibilidade. Assim cada serviço é testado sem depender de outro processo no ar.

**Como a comunicação é testada de verdade.** O `CadastroClientTest` não usa mock: sobe um servidor HTTP mínimo (o `HttpServer` do próprio JDK) fazendo o papel do cadastro, e o cliente conversa com ele pela rede. É o único jeito de provar que o 404 vira 404, que a conexão recusada vira 503 e que o limite de espera realmente interrompe uma resposta lenta.

| Cenário novo | Dados | Resultado esperado | Obtido |
| --- | --- | --- | --- |
| **Cadastro fora do ar ao criar conta** | `CadastroClient` lança indisponibilidade | 503 e nenhuma conta gravada | ✔ |
| **Cadastro fora do ar ao pagar** | idem, com conta aberta | 503 e a conta continua ABERTA | ✔ |
| **Consultar com o cadastro fora do ar** | idem | 200: leitura não depende do cadastro | ✔ |
| Fornecedor inativo | cadastro responde `ativo=false` | 409 | ✔ |
| Editar conta de fornecedor inativado depois | conta criada, fornecedor inativado | 200 | ✔ |
| **Criar duas vezes com a mesma chave** | `Idempotency-Key: compra-papel-001` repetida | 201, depois 200 com o mesmo id; uma conta no banco | ✔ |
| Criar duas vezes sem chave | sem cabeçalho | duas contas, como no monolito | ✔ |
| **Pagar duas vezes com a mesma chave** | `Idempotency-Key: pagamento-001` repetida | 200 nas duas, a segunda com `Idempotency-Replayed` | ✔ |
| Mesma chave em outra conta | chave já usada na conta 1, enviada para a conta 2 | 409 | ✔ |
| Chave em branco | `Idempotency-Key: " "` | 400 | ✔ |
| Situação de outro serviço no filtro | `?situacao=RECEBIDA` em contas a pagar | 400 | ✔ |
| Totais por situação | uma conta aberta, uma paga | contagem e soma corretas | ✔ |
| Cadastro responde 404 (rede real) | servidor de teste devolve 404 | `RecursoNaoEncontradoException` | ✔ |
| Cadastro responde 500 (rede real) | servidor de teste devolve 500 | `ServicoIndisponivelException` | ✔ |
| **Cadastro lento (rede real)** | resposta em 2 s, limite de 1 s | desiste no limite | ✔ |
| **Cadastro desligado (rede real)** | porta sem ninguém escutando | `ServicoIndisponivelException` | ✔ |
| **Relatório com um serviço fora** | contas a receber indisponível | 200, `completo=false`, sem saldos | ✔ |
| **Relatório com os dois fora** | ambos indisponíveis | 503 | ✔ |
| Relatório com período invertido | `de` depois de `ate` | 400, sem nenhuma chamada de rede | ✔ |
| Pessoa excluída | DELETE e depois GET | 204, depois 200 com `ativo=false` | ✔ |
| Pessoa excluída duas vezes | DELETE repetido | 204, depois 409 | ✔ |

**Testes manuais com os quatro serviços no ar**, cujas saídas estão em [`evidencias/microsservicos/`](evidencias/microsservicos/):

- `01-servicos-e-cadastros.txt` — os quatro serviços no ar, dados de exemplo, cadastro e duplicidade
- `02-comunicacao-entre-servicos.txt` — conta criada com dados do cadastro, 404 repassado, nome copiado que não muda, inativação, quitação e relatório completo
- `03-operacoes-repetidas.txt` — `Idempotency-Key` na criação e no pagamento
- `04-falhas-e-indisponibilidade.txt` — **cada serviço desligado de verdade**: 503 ao criar e pagar, leitura funcionando, relatório parcial, relatório 503, religamento e **dados preservados após o reinício**

## 17. Dificuldades Encontradas

### Spring Boot 4 não existe no repositório público

O Spring Initializr ofereceu a versão **4.1.1** como padrão, e o projeto gerado não compilou: o artefato não está publicado no Maven Central, onde a versão mais recente é a **3.5.3**. O `pom.xml` gerado também trazia dependências com nomes do Boot 4 (`spring-boot-starter-webmvc`, `spring-boot-h2console`), inexistentes no 3.x.

Foi preciso reescrever o `pom.xml` inteiro apontando para o 3.5.3 e corrigir os nomes das dependências. **Lição:** o que a ferramenta oferece como padrão nem sempre está disponível de fato; vale conferir no repositório antes de assumir.

### A situação VENCIDA não cabia no modelo

O enunciado lista `VENCIDA` junto com as outras quatro situações, o que sugere gravá-la no banco. Mas, diferente das demais, ela não resulta de uma ação do usuário: ela acontece sozinha, com a passagem do tempo.

Gravá-la exigiria uma rotina diária varrendo a base — e qualquer falha dessa rotina deixaria o banco mentindo. A saída foi calculá-la na leitura e traduzir o filtro nas consultas. Foi a decisão de modelagem que mais exigiu discussão.

### Testes compartilhando o mesmo banco em memória

As classes de teste rodam na mesma JVM e compartilham o banco. A limpeza de uma classe apagava pessoas que ainda tinham contas de outra apontando para elas, estourando violação de chave estrangeira. Resolvido limpando as duas tabelas de conta antes das pessoas, em todas as classes.

No mesmo lote, outro erro mais sutil: a extração do id da resposta usava uma expressão regular gulosa, que capturava o `id` do objeto aninhado em vez do id da conta. Os testes falhavam com 404 em contas que existiam. Trocado por leitura via JsonPath.

### Uma regra que dependia de dados de outro serviço

Ao separar os serviços, a regra "não excluir pessoa com contas vinculadas" deixou de ter como ser verificada: o cadastro não enxerga as tabelas de conta. A primeira ideia, fazer o cadastro perguntar aos serviços de contas, criaria uma dependência circular e faria a exclusão falhar sempre que um deles estivesse fora do ar. A solução foi mudar a regra para inativação, mantendo a intenção original de preservar o histórico (seção 10).

### A chave de idempotência sendo atualizada em vez de recusada

A tabela de requisições processadas usa a própria chave como chave primária, preenchida pelo cliente. O Spring Data, ao receber uma entidade com id já preenchido, entende que ela já existe e faz um `merge` — que, numa corrida entre duas requisições iguais, **atualizaria** a linha da outra em vez de falhar na duplicata. A proteção contra repetição simultânea não funcionaria. Resolvido fazendo a entidade implementar `Persistable` e informar que é nova, o que força um `INSERT` e deixa o banco barrar a segunda.

### _(a completar)_

> Espaço para as demais dificuldades enfrentadas durante o desenvolvimento: aprendizado do Spring Boot, organização do tempo, uso do Git, decisões que precisaram ser revistas.

## 18. Comparação entre as Arquiteturas

As duas versões implementam as mesmas regras de negócio e expõem as mesmas rotas. A diferença está em tudo o que fica em volta delas.

| Aspecto | Monolito | Microsserviços |
| --- | --- | --- |
| **Complexidade de desenvolvimento** | Uma chamada entre módulos é uma chamada de método. Um projeto, um `pom.xml`, um conjunto de testes. | Toda chamada entre serviços exige cliente HTTP, limite de espera, tratamento de 404 × 503 e testes de indisponibilidade. Quatro projetos, quatro configurações. |
| **Facilidade de manutenção** | Simples enquanto o sistema é pequeno: uma busca no código encontra tudo. | Cada serviço é menor e mais fácil de entender sozinho; uma mudança de contrato, porém, exige coordenar quem consome. |
| **Implantação** | Um artefato, um comando. | Quatro processos, com ordem de subida (cadastro antes das contas, contas antes do relatório). |
| **Escalabilidade** | Escala inteiro: para aguentar mais lançamentos de contas a pagar, replica-se também o cadastro e o relatório. | Escala por serviço: só o que está sob carga ganha mais instâncias. |
| **Gerenciamento de dados** | Um banco, chaves estrangeiras, uma transação cobre tudo. | Um banco por serviço, sem chave estrangeira entre eles. A integridade entre bancos passa a ser responsabilidade do código (consulta antes de gravar, inativação em vez de exclusão). |
| **Comunicação entre componentes** | Em memória, instantânea, não falha. | Pela rede: demora, pode falhar, pode não responder. |
| **Tratamento de falhas** | Falha de um módulo é defeito e derruba a requisição (500). | Falha parcial passa a existir: um serviço pode estar fora enquanto os outros funcionam. Surgem o 503, o limite de espera e a degradação do relatório. |
| **Monitoramento** | Um log, um processo para observar. | Quatro logs e quatro `/actuator/health`. Seguir uma requisição entre serviços exige correlação de logs, ainda não implementada. |
| **Desempenho** | Lançar uma conta faz duas consultas no mesmo banco, em memória do mesmo processo. | Lançar uma conta faz duas chamadas HTTP antes de gravar. Na mesma máquina o acréscimo é pequeno; em rede real, cada chamada soma a latência da rede, e o pior caso passa a ser o limite de espera de 3 segundos. |
| **Consistência das informações** | Forte: tudo na mesma transação. | Cada serviço é consistente consigo mesmo. Entre serviços, os nomes copiados podem ficar diferentes do cadastro atual (decisão consciente: a conta registra o nome do momento do lançamento). |
| **Custo operacional** | Uma máquina, um processo. | Quatro processos e quatro bancos para manter, atualizar e acompanhar. |
| **Facilidade para evolução** | Qualquer mudança exige republicar tudo. | Cada serviço evolui e é publicado sozinho, desde que mantenha o contrato da API. |

### O que a migração mostrou na prática

**A regra de negócio quase não mudou; a infraestrutura em volta dela, sim.** Os serviços de contas reaproveitaram as validações, a máquina de estados e a derivação de `VENCIDA` do monolito. O código novo é quase todo sobre a rede: `CadastroClient`, `ServicoIndisponivelException`, o tratamento do 503, a tabela de requisições processadas e os testes de falha.

**Regras que dependiam de olhar dados alheios precisaram ser repensadas.** "Não excluir pessoa com contas" era uma linha de consulta no monolito. Na versão distribuída, ou se cria uma dependência circular, ou se muda a regra. A inativação preservou a intenção da regra (manter o histórico) sem criar o ciclo.

**Problemas que não existiam passaram a existir.** No monolito, "o cliente repetiu a requisição porque não recebeu resposta" não é um cenário relevante. Pela rede, é. A idempotência foi a resposta a um problema que a própria distribuição criou.

**A transação deixou de cobrir tudo.** O ponto mais delicado é a consistência entre bancos. O projeto foi desenhado para que **nenhuma operação precise gravar em dois serviços**. O caso que exigiria isso — baixar automaticamente um saldo em outro serviço ao quitar uma conta, por exemplo — pediria um padrão como a saga, com ações de compensação, porque não existe transação que abranja dois bancos.

### Quando cada uma faz sentido

Para o tamanho atual deste sistema — um domínio pequeno, uma equipe, pouco volume —, **o monolito é a escolha mais adequada**: entrega as mesmas funcionalidades com uma fração da complexidade operacional. Os microsserviços passam a compensar quando surge uma necessidade real que o monolito não atende: equipes diferentes publicando em ritmos diferentes, uma parte do sistema com carga muito maior que as outras, ou a necessidade de que a falha de uma parte não pare o resto.

## 19. Conclusão da Equipe

O projeto foi construído duas vezes com as mesmas regras, e essa repetição foi o que tornou a comparação concreta.

A primeira conclusão é que **microsserviços não são uma forma melhor de organizar código, e sim uma troca**. Ganha-se independência — de implantação, de escala e de falha — e paga-se com rede, com consistência mais fraca e com mais coisas para operar. O monolito bem organizado em camadas já tinha a separação de responsabilidades; o que os microsserviços acrescentaram foi a separação física, com todos os custos dela.

A segunda é que **a preparação feita no monolito facilitou muito a migração**. As decisões tomadas na primeira etapa pensando na segunda — contas a pagar e a receber em tabelas separadas, regras concentradas nos serviços, DTOs separados das entidades, erros centralizados — fizeram com que a divisão fosse, em grande parte, mover código, e não reescrevê-lo.

A terceira é que **o trabalho difícil de um sistema distribuído está nas falhas, não no caminho feliz**. Fazer um serviço chamar outro é simples. Decidir o que acontece quando o outro não responde, quando responde devagar, quando a mesma requisição chega duas vezes ou quando uma regra dependia de dados que agora moram em outro banco foi o que consumiu a maior parte das decisões desta etapa — e é o que os testes de indisponibilidade e de operações repetidas procuram comprovar.

---

# Diagramas

Os diagramas desta primeira parte são da versão monolítica. Os da versão de microsserviços vêm em seguida.

## Diagrama de Classes

```mermaid
classDiagram
    direction LR

    class ContaPagarControlador {
        -ContaPagarServico servico
        +criar(Requisicao) ResponseEntity
        +buscar(situacao, de, ate, ...) ResponseEntity
        +buscarPorId(Long) ResponseEntity
        +atualizar(Long, Requisicao) ResponseEntity
        +pagar(Long, Pagamento) ResponseEntity
        +cancelar(Long) ResponseEntity
        +excluir(Long) ResponseEntity
    }

    class ContaPagarServico {
        -ContaPagarRepositorio repositorio
        -PessoaServico pessoaServico
        -CategoriaServico categoriaServico
        -FormaPagamentoServico formaPagamentoServico
        +criar(Requisicao) Resposta
        +buscar(...) Page
        +pagar(Long, Pagamento) Resposta
        +cancelar(Long) Resposta
        +excluir(Long)
    }

    class ContaPagarRepositorio {
        <<interface>>
        +buscarComFiltros(...) Page
        +existsByFornecedorId(Long) boolean
        +existsByCategoriaId(Long) boolean
    }

    class ContaPagar {
        +getSituacaoAtual() Situacao
        +registrarPagamento(...)
        +cancelar()
        +estaQuitada() boolean
    }

    class ContaPagarDto {
        <<record>>
        Requisicao
        Pagamento
        Resposta
    }

    class TratadorDeErros {
        +tratarNaoEncontrado() 404
        +tratarRegraDeNegocio() 409
        +tratarValidacao() 400
        +tratarErroInesperado() 500
    }

    ContaPagarControlador --> ContaPagarServico
    ContaPagarControlador ..> ContaPagarDto
    ContaPagarServico --> ContaPagarRepositorio
    ContaPagarServico --> PessoaServico
    ContaPagarServico --> CategoriaServico
    ContaPagarServico --> FormaPagamentoServico
    ContaPagarRepositorio ..> ContaPagar
    ContaPagarControlador ..> TratadorDeErros : exceções
```

O mesmo desenho se repete para contas a receber e para os três cadastros.

## Diagrama de Componentes

```mermaid
flowchart TB
    subgraph Externo[" "]
        HTTP["Cliente HTTP"]
    end

    subgraph Monolito["Aplicação monolítica"]
        direction TB

        subgraph Web["Componente Web"]
            CTRL["Controladores REST"]
            ERR["Tratador de Erros"]
            VAL["Validação Bean Validation"]
        end

        subgraph Negocio["Componente de Negócio"]
            SRVC["Serviços de Cadastro"]
            SRVCON["Serviços de Contas"]
        end

        subgraph Dados["Componente de Persistência"]
            REPO["Repositórios Spring Data"]
            ENT["Entidades JPA"]
        end
    end

    BD[("H2")]

    HTTP --> CTRL
    CTRL --> VAL
    CTRL --> SRVC
    CTRL --> SRVCON
    SRVCON --> SRVC
    SRVC --> REPO
    SRVCON --> REPO
    REPO --> ENT
    ENT --> BD
    CTRL -.-> ERR
    SRVC -.-> ERR
    SRVCON -.-> ERR
```

## Diagrama de Pacotes

```mermaid
flowchart TD
    APP["br.edu.ifgoiano.contas<br/><i>MonolitoApplication</i>"]
    CTRL["controlador<br/><i>5 controladores REST</i>"]
    SRV["servico<br/><i>5 serviços</i>"]
    REP["repositorio<br/><i>5 interfaces</i>"]
    MOD["modelo<br/><i>5 entidades + 2 enums</i>"]
    DTO["dto<br/><i>requisição e resposta</i>"]
    EXC["excecao<br/><i>exceções + tratador</i>"]

    APP --> CTRL
    CTRL --> SRV
    CTRL --> DTO
    SRV --> REP
    SRV --> DTO
    SRV --> EXC
    REP --> MOD
    DTO --> MOD
    CTRL --> EXC
```

As dependências apontam sempre em um sentido: controlador conhece serviço, serviço conhece repositório, repositório conhece entidade. Nenhuma camada de baixo conhece a de cima — é isso que permite trocar a camada web sem tocar nas regras de negócio.

## Diagrama de Casos de Uso

> O Mermaid não possui diagrama de casos de uso nativo. A representação abaixo usa um fluxograma com a mesma semântica: ator à esquerda, casos de uso à direita.

```mermaid
flowchart LR
    Usuario(["👤 Usuário<br/>Financeiro"])

    subgraph Sistema["Sistema de Contas a Pagar e a Receber"]
        UC01(["Gerenciar pessoas"])
        UC02(["Gerenciar categorias"])
        UC03(["Gerenciar formas de pagamento"])
        UC04(["Lançar conta a pagar"])
        UC05(["Lançar conta a receber"])
        UC06(["Registrar pagamento"])
        UC07(["Registrar recebimento"])
        UC08(["Cancelar conta"])
        UC09(["Consultar por período"])
        UC10(["Consultar por situação"])
    end

    Usuario --> UC01
    Usuario --> UC02
    Usuario --> UC03
    Usuario --> UC04
    Usuario --> UC05
    Usuario --> UC06
    Usuario --> UC07
    Usuario --> UC08
    Usuario --> UC09
    Usuario --> UC10

    UC04 -.->|requer| UC01
    UC04 -.->|requer| UC02
    UC05 -.->|requer| UC01
    UC05 -.->|requer| UC02
    UC06 -.->|requer| UC03
    UC06 -.->|requer| UC04
    UC07 -.->|requer| UC03
    UC07 -.->|requer| UC05
```

## Diagrama de Sequência

Lançamento e quitação de uma conta a pagar, incluindo a tentativa de pagar duas vezes:

```mermaid
sequenceDiagram
    actor U as Usuário
    participant C as ContaPagarControlador
    participant S as ContaPagarServico
    participant PS as PessoaServico
    participant R as ContaPagarRepositorio
    participant E as ContaPagar
    participant T as TratadorDeErros
    participant BD as Banco H2

    U->>C: POST /api/contas-pagar
    activate C
    Note over C: Bean Validation confere<br/>campos e datas
    C->>S: criar(requisicao)
    activate S
    S->>PS: buscarEntidade(fornecedorId)
    PS->>BD: SELECT pessoa
    BD-->>PS: registro
    PS-->>S: Pessoa
    S->>E: new ContaPagar() + situacao ABERTA
    S->>R: save(conta)
    R->>BD: INSERT
    BD-->>R: id gerado
    S-->>C: Resposta
    deactivate S
    C-->>U: 201 Created
    deactivate C

    U->>C: POST /api/contas-pagar/1/pagar
    activate C
    C->>S: pagar(1, pagamento)
    activate S
    S->>R: findById(1)
    R-->>S: ContaPagar
    S->>E: estaQuitada()
    E-->>S: false
    S->>E: registrarPagamento(data, valor, forma)
    Note over E: situacao passa a PAGA
    S-->>C: Resposta
    deactivate S
    C-->>U: 200 OK, situacao PAGA
    deactivate C

    U->>C: POST /api/contas-pagar/1/pagar (repetido)
    activate C
    C->>S: pagar(1, pagamento)
    activate S
    S->>R: findById(1)
    R-->>S: ContaPagar
    S->>E: estaQuitada()
    E-->>S: true
    S--xT: RegraDeNegocioException
    deactivate S
    activate T
    T-->>U: 409 Conflict
    deactivate T
    deactivate C
```

## Diagramas da versão de microsserviços

Os diagramas de arquitetura e de comunicação estão nas seções 9 e 13; os DER de cada serviço, na seção 12.

### Diagrama de Classes — contas-pagar-service

```mermaid
classDiagram
    direction LR

    class ContaPagarControlador {
        -ContaPagarServico servico
        +criar(chave, Requisicao) ResponseEntity
        +buscar(situacao, de, ate, ...) ResponseEntity
        +totais(de, ate) ResponseEntity
        +pagar(id, chave, Pagamento) ResponseEntity
        +cancelar(id) ResponseEntity
        +excluir(id) ResponseEntity
    }

    class ContaPagarServico {
        -ContaPagarRepositorio repositorio
        -RequisicaoProcessadaRepositorio requisicoes
        -CadastroClient cadastro
        +criar(Requisicao, chave) Resultado
        +pagar(id, Pagamento, chave) Resultado
        +totais(de, ate) TotaisDto
        -buscarRepeticao(chave, operacao, id)
        -registrar(chave, operacao, id)
    }

    class CadastroClient {
        -RestClient restClient
        +buscarPessoa(id) Cadastro
        +buscarCategoria(id) Cadastro
        +buscarFormaPagamento(id) Cadastro
    }

    class ContaPagar {
        -Long fornecedorId
        -String fornecedorNome
        -Long categoriaId
        -String categoriaNome
        +getSituacaoAtual() Situacao
        +registrarPagamento(data, valor, formaId, formaNome)
        +cancelar()
    }

    class RequisicaoProcessada {
        -String chave
        -Operacao operacao
        -Long contaId
        +isNew() boolean
    }

    class TratadorDeErros {
        +tratarNaoEncontrado() 404
        +tratarRegraDeNegocio() 409
        +tratarServicoIndisponivel() 503
        +tratarValidacao() 400
    }

    ContaPagarControlador --> ContaPagarServico
    ContaPagarServico --> ContaPagarRepositorio
    ContaPagarServico --> RequisicaoProcessadaRepositorio
    ContaPagarServico --> CadastroClient
    ContaPagarRepositorio ..> ContaPagar
    RequisicaoProcessadaRepositorio ..> RequisicaoProcessada
    CadastroClient ..> TratadorDeErros : 404 / 503
```

Comparado ao monolito, o `ContaPagarServico` deixou de depender de `PessoaServico`, `CategoriaServico` e `FormaPagamentoServico` — agora depende de um único `CadastroClient`, que esconde a rede. O contas-receber-service tem o mesmo desenho.

### Diagrama de Componentes

```mermaid
flowchart TB
    HTTP["Cliente HTTP"]

    subgraph CAD["cadastro-service"]
        CADW["Web: controladores<br/>+ tratador de erros"]
        CADN["Negócio: serviços<br/>de cadastro"]
        CADP["Persistência: JPA<br/>+ Flyway"]
    end

    subgraph CP["contas-pagar-service"]
        CPW["Web"]
        CPN["Negócio: regras<br/>+ idempotência"]
        CPI["Integração:<br/>CadastroClient"]
        CPP["Persistência"]
    end

    subgraph CR["contas-receber-service"]
        CRW["Web"]
        CRN["Negócio"]
        CRI["Integração:<br/>CadastroClient"]
        CRP["Persistência"]
    end

    subgraph REL["relatorio-service"]
        RW["Web"]
        RN["Negócio: composição<br/>e degradação"]
        RI["Integração:<br/>ContasClient ×2"]
    end

    HTTP --> CADW & CPW & CRW & RW
    CADW --> CADN --> CADP --> BD1[("H2 cadastro")]
    CPW --> CPN --> CPP --> BD2[("H2 contas-pagar")]
    CPN --> CPI -->|HTTP| CADW
    CRW --> CRN --> CRP --> BD3[("H2 contas-receber")]
    CRN --> CRI -->|HTTP| CADW
    RW --> RN --> RI
    RI -->|HTTP| CPW
    RI -->|HTTP| CRW
```

### Diagrama de Pacotes — contas-pagar-service

```mermaid
flowchart TD
    APP["br.edu.ifgoiano.contaspagar<br/><i>ContasPagarServiceApplication</i>"]
    CTRL["controlador"]
    SRV["servico"]
    INT["integracao<br/><i>único pacote que usa a rede</i>"]
    REP["repositorio"]
    MOD["modelo"]
    DTO["dto"]
    EXC["excecao"]

    APP --> CTRL
    CTRL --> SRV
    CTRL --> DTO
    SRV --> INT
    SRV --> REP
    SRV --> DTO
    SRV --> EXC
    INT --> EXC
    REP --> MOD
    DTO --> MOD
```

O pacote `integracao` é a única novidade em relação ao monolito. Ele fica *abaixo* do serviço, no mesmo nível do repositório: para a regra de negócio, buscar uma pessoa no cadastro e buscar uma conta no banco são a mesma coisa — uma fonte de dados que pode falhar.

### Diagrama de Casos de Uso

```mermaid
flowchart LR
    Usuario(["👤 Usuário<br/>Financeiro"])

    subgraph SCAD["cadastro-service"]
        UC01(["Gerenciar pessoas"])
        UC02(["Gerenciar categorias"])
        UC03(["Gerenciar formas de pagamento"])
        UC11(["Inativar cadastro"])
    end

    subgraph SCP["contas-pagar-service"]
        UC04(["Lançar conta a pagar"])
        UC06(["Registrar pagamento"])
        UC08a(["Cancelar conta a pagar"])
        UC09a(["Consultar contas a pagar"])
    end

    subgraph SCR["contas-receber-service"]
        UC05(["Lançar conta a receber"])
        UC07(["Registrar recebimento"])
        UC08b(["Cancelar conta a receber"])
        UC09b(["Consultar contas a receber"])
    end

    subgraph SREL["relatorio-service"]
        UC12(["Consultar resumo financeiro"])
    end

    Usuario --> UC01 & UC02 & UC03 & UC11
    Usuario --> UC04 & UC06 & UC08a & UC09a
    Usuario --> UC05 & UC07 & UC08b & UC09b
    Usuario --> UC12

    UC04 -.->|"consulta pela rede"| UC01
    UC04 -.->|"consulta pela rede"| UC02
    UC06 -.->|"consulta pela rede"| UC03
    UC05 -.->|"consulta pela rede"| UC01
    UC07 -.->|"consulta pela rede"| UC03
    UC12 -.->|"consulta pela rede"| UC09a
    UC12 -.->|"consulta pela rede"| UC09b
```

Os casos de uso são os mesmos do monolito, mais a inativação e o resumo financeiro. As linhas tracejadas, que no monolito eram dependências internas, agora atravessam a fronteira entre serviços — e cada uma delas é um ponto onde a rede pode falhar.

### Diagrama de Sequência — lançar e pagar com o cadastro, repetição e falha

```mermaid
sequenceDiagram
    actor U as Usuário
    participant CP as contas-pagar-service
    participant CL as CadastroClient
    participant CAD as cadastro-service
    participant BD as Banco contas-pagar

    U->>CP: POST /api/contas-pagar<br/>Idempotency-Key: k1
    CP->>BD: chave k1 já existe?
    BD-->>CP: não
    CP->>CL: buscarPessoa(1)
    CL->>CAD: GET /api/pessoas/1
    CAD-->>CL: 200 {nome, ativo: true}
    CP->>CL: buscarCategoria(1)
    CL->>CAD: GET /api/categorias/1
    CAD-->>CL: 200
    CP->>BD: INSERT conta + INSERT chave k1<br/>(mesma transação)
    CP-->>U: 201 Created

    Note over U,CP: a resposta se perde e o usuário repete
    U->>CP: POST /api/contas-pagar<br/>Idempotency-Key: k1
    CP->>BD: chave k1 já existe?
    BD-->>CP: sim, conta 7
    CP-->>U: 200 OK, mesma conta<br/>Idempotency-Replayed: true

    Note over CAD: cadastro-service cai
    U->>CP: POST /api/contas-pagar/7/pagar
    CP->>BD: conta 7 (regras locais: não paga, não cancelada)
    CP->>CL: buscarFormaPagamento(2)
    CL-xCAD: GET /api/formas-pagamento/2
    Note over CL: conexão recusada ou<br/>3 s sem resposta
    CL-->>CP: ServicoIndisponivelException
    CP-->>U: 503 Service Unavailable<br/>(nada foi gravado)

    U->>CP: GET /api/contas-pagar/7
    CP->>BD: SELECT conta 7
    CP-->>U: 200 OK (nome vem da cópia gravada)
```

### Diagrama de Sequência — relatório com um serviço fora do ar

```mermaid
sequenceDiagram
    actor U as Usuário
    participant R as relatorio-service
    participant CP as contas-pagar-service
    participant CR as contas-receber-service

    U->>R: GET /api/relatorios/resumo
    R->>CP: GET /api/contas-pagar/totais
    CP-->>R: 200 totais
    R-xCR: GET /api/contas-receber/totais
    Note over R: falha registrada no log,<br/>serviço anotado como indisponível
    R-->>U: 200 completo=false<br/>indisponiveis=[contas-receber-service]<br/>saldos nulos
```
