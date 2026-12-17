# ingressos.dev

[![CI](https://github.com/Joaomagh/ingressos/actions/workflows/ci.yml/badge.svg)](https://github.com/Joaomagh/ingressos/actions/workflows/ci.yml)

Plataforma de ingressos para **eventos de tecnologia** (conferências, workshops, meetups, lives). Quem compra escolhe o ingresso, paga e acompanha o pedido ao vivo até receber o QR code. Quem organiza vê as vendas por lote e faz o check-in pela câmera do celular.

O pagamento passa pelo [CredPay](https://credpay.joaomagdev.workers.dev), um gateway que eu também construí, integrado do jeito que uma empresa real integra Stripe ou Mercado Pago: chave só no backend, idempotência, webhook assinado e reconciliação.

> **Modo demonstração:** todo pagamento é fictício. Nenhum valor é cobrado. Pagamentos até R$ 1.000 são aprovados; acima disso, recusados.

**▶ Demo no ar: [ingressos.138-2-243-253.sslip.io](https://ingressos.138-2-243-253.sslip.io)** · entre como produtor demo em *Sou produtor*.

![Compra na demo publicada: escolher ingresso, pagar e ver o pedido confirmado ao vivo com o QR code](docs/prints/demo.gif)

<sub>Roda numa VM ARM do Oracle Cloud (Always Free) junto com outros projetos, atrás de um Caddy com HTTPS automático. Passo a passo em [docs/DEPLOY.md](docs/DEPLOY.md); roteiro de conferência em [docs/QA.md](docs/QA.md).</sub>

| Vitrine | Pedido confirmado ao vivo |
|---|---|
| ![Vitrine de eventos](docs/prints/1-vitrine.png) | ![Pedido com QR code](docs/prints/3-pedido.png) |
| **Painel do produtor** | **Check-in na portaria** |
| ![Painel do produtor](docs/prints/4-painel.png) | ![Check-in liberado](docs/prints/5-checkin.png) |

<sub>Prints gerados pelos próprios testes E2E (`npm run prints`).</sub>

## O que tem de interessante aqui

| Problema | Como foi resolvido |
|---|---|
| **Vender a última vaga para duas pessoas** | A reserva é um `UPDATE lote SET ocupados = ocupados + q WHERE ocupados + q <= quantidade`. O banco decide; não existe "ler e depois gravar". Um teste dispara 40 compras simultâneas para 5 vagas e confere que saem exatamente 5. |
| **Virada de lote** | O lote vigente é calculado dentro da transação da compra (primeiro lote aberto com vaga, pela ordem). Sem job para "virar" lote, sem janela de inconsistência. |
| **Pagamento aprovado depois que a reserva expirou** | Toda mudança de estado é condicional (`UPDATE ... WHERE situacao = :de`). Se o pagamento chega tarde, o pedido vai para `ESTORNO_PENDENTE` e um job pede o estorno no gateway. Testado com 15 rodadas da corrida expirar × aprovar. |
| **Webhook repetido, falso ou atrasado** | Assinatura HMAC-SHA256 comparada em tempo constante, janela de tolerância do timestamp e caixa de entrada com chave única (`on conflict do nothing`): o mesmo evento aplicado duas vezes não muda nada. |
| **Webhook que nunca chega** | Job de reconciliação consulta no gateway os pedidos parados e aplica o resultado pelo mesmo caminho do webhook. |
| **Gateway fora do ar** | Timeouts curtos; erro 5xx ou de rede vira `GatewayIndisponivel` e um job tenta de novo com a mesma `Idempotency-Key`, então nunca cobra duas vezes. |
| **Clique duplo no "Pagar"** | O frontend gera uma `Idempotency-Key` por tentativa de checkout; o backend devolve o mesmo pedido. |
| **Ingresso usado duas vezes na portaria** | Check-in é um `UPDATE ... WHERE situacao = 'VALIDO' RETURNING`: o segundo leitor recebe "já utilizado às 19:42". |
| **Cancelar um evento com centenas de pedidos pagos** | Uma transação fecha as vendas e move os pedidos pagos para `ESTORNO_PENDENTE`; um job estorna em lotes e repete até o gateway confirmar. Compras em andamento travam o evento com `FOR SHARE`, então nenhuma escapa do cancelamento, e um pagamento aprovado depois dele também é estornado. |
| **Comprador sem login** | Cada pedido tem um token aleatório de 256 bits comparado em tempo constante; o link do pedido é a chave de acesso. |

## Fluxo do pedido

```mermaid
stateDiagram-v2
    [*] --> AGUARDANDO_PAGAMENTO: pago
    [*] --> CONFIRMADO: gratuito
    AGUARDANDO_PAGAMENTO --> CONFIRMADO: aprovado (webhook ou reconciliação)
    AGUARDANDO_PAGAMENTO --> RECUSADO: recusado → devolve a vaga
    AGUARDANDO_PAGAMENTO --> EXPIRADO: 10 min sem resposta → devolve a vaga
    EXPIRADO --> ESTORNO_PENDENTE: aprovado tarde demais
    AGUARDANDO_PAGAMENTO --> CANCELADO: evento cancelado
    CONFIRMADO --> ESTORNO_PENDENTE: evento cancelado (pago)
    CONFIRMADO --> CANCELADO: evento cancelado (gratuito)
    CANCELADO --> ESTORNO_PENDENTE: aprovado depois do cancelamento
    ESTORNO_PENDENTE --> ESTORNADO: job pede o estorno
    CONFIRMADO --> [*]: ingressos emitidos com QR
```

```mermaid
flowchart LR
    A[Angular 22] -- REST + SSE --> B[Spring Boot 4]
    B -- JdbcClient --> C[(PostgreSQL 17)]
    B -- POST /v1/pagamentos<br/>Idempotency-Key --> D[CredPay]
    D -- webhook assinado --> B
    B -. jobs: expirar, reconciliar,<br/>reenviar, estornar .-> B
```

## Stack

**Backend:** Java 21, Spring Boot 4.2, JdbcClient com SQL explícito, Flyway, PostgreSQL 17, Spring Security (JWT HS256 para o produtor demo), virtual threads, SSE.
**Testes:** JUnit 5, Testcontainers (Postgres de verdade), WireMock para o contrato do CredPay, MockMvc pela cadeia de segurança real.
**Frontend:** Angular 22 zoneless com signals e `rxResource`, componentes standalone, Tailwind v4 com tokens claro/escuro, Vitest.
**Infra:** Docker Compose, Caddy, GitHub Actions (build, testes, E2E com Playwright, gitleaks).

## Como rodar

Pré-requisitos: Java 21, Node 24, Docker.

```bash
docker compose up -d                      # Postgres em localhost:55432
cd backend && ./mvnw spring-boot:run      # API em http://localhost:8080
cd frontend && npm ci && npm start        # http://localhost:4200
```

Sem `CREDPAY_API_KEY` configurada, o backend usa um **gateway simulado** com as mesmas regras do CredPay (aprova até R$ 1.000, decide em ~2,5 s), então tudo funciona offline. Para usar o CredPay de verdade, copie `.env.example` para `.env` e preencha a chave e o segredo do webhook.

Roteiro rápido para ver tudo:

1. Na vitrine, abra o **Workshop de Spring Boot** (o 1º lote já esgotou; você cai no 2º).
2. Compre 1 ingresso e veja o pedido sair de "aguardando" para "confirmado" sozinho, com o QR.
3. Tente o **passe completo da conferência** (R$ 1.290): o pagamento é recusado e a vaga volta.
4. Em **Sou produtor → Entrar como produtor demo**, abra o check-in do workshop e digite o código do ingresso. Na segunda vez, a entrada é negada.

### Testes

```bash
cd backend && ./mvnw verify               # 46 testes: unitários + integração com Testcontainers
cd frontend && npx ng test --watch=false  # 14 testes (Vitest)
cd frontend && npm run e2e                # 16 testes ponta a ponta (Playwright, desktop e celular)
```

## Documentação

- [Planejamento](docs/PLANEJAMENTO.md): arquitetura, modelo de dados, máquina de estados, integração com o CredPay.
- [Backlog](docs/BACKLOG.md): o que já foi feito e o que vem depois.
- [Deploy](docs/DEPLOY.md): produção em uma máquina com Docker e HTTPS automático.

Todos os eventos, pessoas e organizações dos dados de exemplo são fictícios.
