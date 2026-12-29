# ingressos.dev

[![CI](https://github.com/Joaomagh/ingressos/actions/workflows/ci.yml/badge.svg)](https://github.com/Joaomagh/ingressos/actions/workflows/ci.yml)

Ticketing for **tech events** (conferences, workshops, meetups, live streams). Buyers pick a ticket, pay and watch the order update live until the QR code arrives. Organizers see sales per price tier and check people in with a phone camera.

Payments go through [CredPay](https://credpay.joaomagdev.workers.dev), a payment gateway I also built, integrated the way you would integrate a real provider: API key on the backend only, idempotency, signed webhooks and reconciliation.

**▶ [Live demo](https://ingressos.138-2-243-253.sslip.io)** · no sign-up needed. To see the organizer side, click *Sou produtor* and enter as the demo organizer.

> **Demo mode:** all payments are fake and nobody is charged. Amounts up to R$ 1,000 are approved; anything above is declined. The interface and the code are in Portuguese.

![Buying a ticket on the live demo: pick, pay and see the confirmed order with its QR code](docs/prints/demo.gif)

| Event list | Order confirmed live |
|---|---|
| ![Event list](docs/prints/1-vitrine.png) | ![Order with QR code](docs/prints/3-pedido.png) |
| **Organizer dashboard** | **Door check-in** |
| ![Organizer dashboard](docs/prints/4-painel.png) | ![Successful check-in](docs/prints/5-checkin.png) |

## Engineering highlights

| Problem | Solution | Test |
|---|---|---|
| Two people buy the last seat | A conditional `UPDATE` reserves it, so the database decides. No read-then-write. 40 concurrent buyers, 5 seats, exactly 5 sold. | [PedidoIT](backend/src/test/java/dev/ingressos/pedidos/PedidoIT.java) |
| Double click on "Pay" | One `Idempotency-Key` per checkout attempt returns the same order. | [PedidoIT](backend/src/test/java/dev/ingressos/pedidos/PedidoIT.java) |
| Forged, old or repeated webhook | HMAC-SHA256 signature, timestamp window and a unique event key: applying an event twice changes nothing. | [PagamentoIT](backend/src/test/java/dev/ingressos/pagamentos/PagamentoIT.java) |
| Webhook never arrives | A reconciliation job asks the gateway about stuck orders. | [PagamentoIT](backend/src/test/java/dev/ingressos/pagamentos/PagamentoIT.java) |
| Payment approved after the reservation expired | State changes are conditional, so the late order moves to refund instead of taking a seat. | [PagamentoIT](backend/src/test/java/dev/ingressos/pagamentos/PagamentoIT.java) |
| Same QR code scanned on two phones | `UPDATE ... RETURNING` lets only one in. | [PainelIT](backend/src/test/java/dev/ingressos/produtor/PainelIT.java) |
| Canceling an event with paid orders | Sales close, paid orders are queued and a job refunds them until the gateway confirms. | [CancelarEventoIT](backend/src/test/java/dev/ingressos/produtor/CancelarEventoIT.java) |

## Architecture

```mermaid
flowchart LR
    A[Angular 22] -- REST + SSE --> B[Spring Boot 4]
    B -- JdbcClient --> C[(PostgreSQL 17)]
    B -- "POST /v1/pagamentos<br/>Idempotency-Key" --> D[CredPay]
    D -- signed webhook --> B
    B -. "jobs: expire, reconcile,<br/>retry, refund" .-> B
```

Order states keep their names from the code:

```mermaid
stateDiagram-v2
    [*] --> AGUARDANDO_PAGAMENTO: paid ticket
    [*] --> CONFIRMADO: free ticket
    AGUARDANDO_PAGAMENTO --> CONFIRMADO: approved
    AGUARDANDO_PAGAMENTO --> RECUSADO: declined, seat released
    AGUARDANDO_PAGAMENTO --> EXPIRADO: 10 min without answer
    EXPIRADO --> ESTORNO_PENDENTE: approved too late
    AGUARDANDO_PAGAMENTO --> CANCELADO: event canceled
    CONFIRMADO --> ESTORNO_PENDENTE: event canceled (paid)
    CONFIRMADO --> CANCELADO: event canceled (free)
    CANCELADO --> ESTORNO_PENDENTE: approved after cancellation
    ESTORNO_PENDENTE --> ESTORNADO: refunded
```

## Stack

- **Backend:** Java 21, Spring Boot 4, JdbcClient with explicit SQL, Flyway, PostgreSQL 17, Spring Security (JWT), virtual threads, Server-Sent Events
- **Frontend:** Angular 22 (zoneless, signals, standalone components), Tailwind CSS 4
- **Tests:** JUnit 5, Testcontainers, WireMock, MockMvc, Vitest, Playwright
- **Infrastructure:** Docker Compose, Caddy, Oracle Cloud (ARM VM), GitHub Actions, gitleaks

## Run it locally

You need Java 21, Node 24 and Docker.

```bash
docker compose up -d                      # PostgreSQL on localhost:55432
cd backend && ./mvnw spring-boot:run      # API on http://localhost:8080
cd frontend && npm ci && npm start        # http://localhost:4200
```

Without `CREDPAY_API_KEY`, the backend uses a built-in fake gateway with the same rules, so everything works offline. To use CredPay, copy `.env.example` to `.env` and fill in the API key and webhook secret.

## Tests

```bash
cd backend && ./mvnw verify               # unit and integration tests (Testcontainers)
cd frontend && npx ng test --watch=false  # component tests (Vitest)
cd frontend && npm run e2e                # end-to-end, desktop and mobile (Playwright)
```

## More (in Portuguese)

[Planning](docs/PLANEJAMENTO.md) · [Backlog](docs/BACKLOG.md) · [Deploy](docs/DEPLOY.md) · [QA script](docs/QA.md)

All events, people and organizations in the sample data are fictitious.

## License

[MIT](LICENSE)
