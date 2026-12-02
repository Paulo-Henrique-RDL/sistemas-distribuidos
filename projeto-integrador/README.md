# Contas a Pagar e a Receber

Projeto Integrador da disciplina de Sistemas Distribuídos. Sistema de controle financeiro construído em duas etapas: primeiro como **aplicação monolítica**, depois decomposto em **microsserviços**.

Este repositório contém **as duas versões**: a monolítica, em [`monolito/`](monolito/), e a de microsserviços, em [`microsservicos/`](microsservicos/). As duas implementam as mesmas regras de negócio e expõem as mesmas rotas.

> **Integrante:** Paulo Henrique Rodrigues de Lima

## Requisitos

- **JDK 21 ou superior** — confira com `java -version`
- Nada além disso: o Maven vem embutido no projeto (Maven Wrapper) e o banco H2 não precisa de instalação

## Como executar a versão monolítica

```sh
cd monolito
./mvnw spring-boot:run
```

No Windows, use `mvnw` em vez de `./mvnw`.

A aplicação sobe em **http://localhost:8080**. O banco é criado automaticamente na primeira execução, em `monolito/dados/contas.mv.db`.

### Primeiros passos

O sistema sobe com o banco vazio. Para criar um cadastro mínimo e lançar uma conta:

```sh
# 1. um fornecedor
curl -X POST http://localhost:8080/api/pessoas \
  -H "Content-Type: application/json" \
  -d '{"nome":"Papelaria Central","documento":"12.345.678/0001-90","tipo":"FORNECEDOR"}'

# 2. uma categoria
curl -X POST http://localhost:8080/api/categorias \
  -H "Content-Type: application/json" \
  -d '{"nome":"Material de escritorio"}'

# 3. uma forma de pagamento
curl -X POST http://localhost:8080/api/formas-pagamento \
  -H "Content-Type: application/json" -d '{"nome":"PIX"}'

# 4. uma conta a pagar
curl -X POST http://localhost:8080/api/contas-pagar \
  -H "Content-Type: application/json" \
  -d '{"descricao":"Compra de papel","fornecedorId":1,"categoriaId":1,
       "valor":450.00,"dataEmissao":"2026-10-01","dataVencimento":"2026-11-10"}'

# 5. registrar o pagamento
curl -X POST http://localhost:8080/api/contas-pagar/1/pagar \
  -H "Content-Type: application/json" \
  -d '{"dataPagamento":"2026-10-20","valorPago":450.00,"formaPagamentoId":1}'
```

Se preferir começar com dados prontos, aplique `scripts/carga-exemplo.sql` pelo console do banco.

### Console do banco

**http://localhost:8080/h2-console**

| Campo | Valor |
| --- | --- |
| JDBC URL | `jdbc:h2:file:./dados/contas` |
| Usuário | `sa` |
| Senha | *(em branco)* |

### Testes

```sh
cd monolito
./mvnw test
```

São 32 testes cobrindo regras de negócio, endpoints, integração com o banco, entradas inválidas, situações de erro e operações duplicadas.

## Como executar a versão de microsserviços

São quatro serviços, cada um com seu processo, sua porta e — exceto o relatório — seu próprio banco:

| Serviço | Porta | Responsabilidade | Depende de |
| --- | --- | --- | --- |
| `cadastro-service` | 8101 | pessoas, categorias e formas de pagamento | — |
| `contas-pagar-service` | 8102 | contas a pagar e pagamento | cadastro |
| `contas-receber-service` | 8103 | contas a receber e recebimento | cadastro |
| `relatorio-service` | 8104 | resumo financeiro (sem banco) | contas a pagar e a receber |

Ligue cada um em um terminal, **nesta ordem**, a partir da pasta `microsservicos`:

```sh
cd microsservicos
./mvnw -f cadastro-service spring-boot:run         # terminal 1
./mvnw -f contas-pagar-service spring-boot:run     # terminal 2
./mvnw -f contas-receber-service spring-boot:run   # terminal 3
./mvnw -f relatorio-service spring-boot:run        # terminal 4
```

Os bancos são criados pelo Flyway na primeira execução, **já com dados de exemplo**. Para conferir: `http://localhost:8101/actuator/health` (e 8102, 8103, 8104).

### Experimentando

```sh
# lançar uma conta: o contas-pagar-service confirma fornecedor e categoria no cadastro-service
curl -X POST http://localhost:8102/api/contas-pagar \
  -H "Content-Type: application/json" \
  -d '{"descricao":"Toner","fornecedorId":1,"categoriaId":1,
       "valor":380.00,"dataEmissao":"2026-12-01","dataVencimento":"2026-12-22"}'

# repetir com segurança: a mesma Idempotency-Key devolve a mesma conta, sem criar outra
curl -X POST http://localhost:8102/api/contas-pagar \
  -H "Idempotency-Key: toner-dez" -H "Content-Type: application/json" \
  -d '{"descricao":"Toner","fornecedorId":1,"categoriaId":1,
       "valor":380.00,"dataEmissao":"2026-12-01","dataVencimento":"2026-12-22"}'

# resumo financeiro: o relatorio-service junta os totais dos dois servicos de contas
curl http://localhost:8104/api/relatorios/resumo
```

Desligue o `cadastro-service` (Ctrl+C) e repita o primeiro comando: a resposta é **503**, e consultar contas continua funcionando. Desligue um serviço de contas e o relatório responde **parcial**, avisando qual faltou.

### Testes

```sh
cd microsservicos
./mvnw -f contas-pagar-service test     # e os outros três
```

São 90 testes, incluindo comunicação real por HTTP, serviço fora do ar, tempo de espera esgotado e operações repetidas. Nenhum serviço precisa estar ligado para rodá-los.

## Endpoints

| Recurso | Rotas |
| --- | --- |
| Pessoas | `/api/pessoas` — POST, GET, GET/{id}, PUT/{id}, DELETE/{id} |
| Categorias | `/api/categorias` — mesmas operações |
| Formas de pagamento | `/api/formas-pagamento` — mesmas operações |
| Contas a pagar | `/api/contas-pagar` + `POST /{id}/pagar` e `POST /{id}/cancelar` |
| Contas a receber | `/api/contas-receber` + `POST /{id}/receber` e `POST /{id}/cancelar` |
| Totais *(microsserviços)* | `GET /api/contas-pagar/totais` e `GET /api/contas-receber/totais` |
| Relatório *(microsserviços)* | `GET /api/relatorios/resumo?de=&ate=` |

Consultas por período e situação:

```
GET /api/contas-pagar?situacao=VENCIDA
GET /api/contas-pagar?de=2026-10-01&ate=2026-10-31
GET /api/contas-receber?situacao=ABERTA&clienteId=3
```

A descrição completa das APIs, com corpo de requisição e códigos de resposta, está em [`docs/documentacao.md`](docs/documentacao.md).

## Estrutura do repositório

```
contas-pagar-receber/
├── monolito/          versão monolítica: uma aplicação Spring Boot
│   └── src/main/java/br/edu/ifgoiano/contas/
│       ├── modelo/        entidades e enums
│       ├── repositorio/   acesso a dados
│       ├── servico/       regras de negócio
│       ├── controlador/   endpoints REST
│       ├── dto/           objetos de transferência
│       └── excecao/       exceções e tratamento de erros
├── microsservicos/    versão distribuída: quatro aplicações Spring Boot
│   ├── cadastro-service/
│   ├── contas-pagar-service/      cada uma com controlador, servico, repositorio,
│   ├── contas-receber-service/    modelo, dto, excecao e integracao
│   └── relatorio-service/
├── docs/
│   ├── documentacao.md    documentação e decisões arquiteturais das duas versões
│   └── evidencias/        saídas dos testes (monolito e microsservicos/)
└── scripts/
    ├── schema.sql         estrutura do banco do monolito
    └── carga-exemplo.sql  dados de exemplo do monolito (opcional)
```

## Tecnologias

Java 21, Spring Boot 3.5.3 (Web, Data JPA, Validation, Actuator), Hibernate, banco H2 em arquivo, JUnit 5 e MockMvc.

Na versão de microsserviços, também: `RestClient` para a comunicação entre serviços, Flyway para versionar os bancos e Mockito para simular serviços fora do ar nos testes. Os scripts de banco de cada serviço ficam em `src/main/resources/db/`.
