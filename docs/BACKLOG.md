# Backlog do MVP

Legenda: ✅ feito · 🚧 em andamento · ⬜ a fazer. Cada item vira uma branch e um PR para `main`.

## Fase 0: base

- ✅ **B0.1** Repositório: `.gitignore`, `.env.example`, `.editorconfig`, README inicial, gitleaks.
- ✅ **B0.2** CI em `.github/workflows/ci.yml`: backend (`mvn -B verify`) e frontend (`npm ci`, `ng build`, `ng test`).
- ✅ **B0.3** `docker-compose.yml` com PostgreSQL para desenvolvimento.

## Fase 1: backend

- ✅ **B1.1** Esqueleto Spring Boot 4 / Java 21: Flyway, Actuator, ProblemDetail, Testcontainers.
- ✅ **B1.2** Schema inicial (produtor, evento, tipo de ingresso, lote, pedido, ingresso, webhook) + seed com eventos de exemplo.
- ✅ **B1.3** Catálogo público: `GET /api/eventos`, `GET /api/eventos/{slug}` com tipos de ingresso e lote vigente.
- ✅ **B1.4** Criar pedido: lote vigente na transação, reserva com `UPDATE` condicional, prazo de 10 min, gratuito confirma na hora. **Teste de concorrência.**
- ✅ **B1.5** Porta `GatewayPagamento` + adaptador CredPay (WireMock) + gateway simulado para demo.
- ✅ **B1.6** Pagamento do pedido: cria no gateway com idempotência; job repete criação que falhou.
- ✅ **B1.7** Webhook CredPay: HMAC, janela de tempo, inbox idempotente, transições condicionais.
- ✅ **B1.8** Jobs: expirar pedidos (devolve vaga), reconciliar pagamentos, processar estornos. Aprovado após expirar → estorno.
- ✅ **B1.9** Ingressos: emissão na confirmação, código aleatório para o QR, consulta do pedido por token.
- ✅ **B1.10** SSE do pedido (atualização ao vivo).
- ✅ **B1.11** Segurança: lista fechada de rotas, login demo do produtor (JWT), testes pela cadeia real.
- ✅ **B1.12** Painel do produtor: resumo de vendas por evento/lote, participantes, check-in por código.

## Fase 2: frontend

- ✅ **F2.1** Esqueleto Angular 22 + Tailwind + tokens (claro/escuro) + layout + selo de demonstração.
- ✅ **F2.2** Vitrine: lista de eventos com skeleton e estado vazio.
- ✅ **F2.3** Página do evento: agenda resumida, tipos de ingresso, lote vigente, esgotado.
- ✅ **F2.4** Checkout em 1 tela: dados do comprador, contador da reserva, pagar.
- ✅ **F2.5** Acompanhamento do pedido ao vivo (SSE) + ingressos com QR.
- ✅ **F2.6** Painel do produtor: entrar como demo, vendas, participantes.
- ✅ **F2.7** Check-in pelo celular (câmera lendo QR) com fallback de digitar o código.

## Fase 3: entrega

- ✅ **E3.1** README de portfólio: o que faz, desafios resolvidos, diagrama, como rodar, prints, link da demo e GIF gravado na URL publicada.
- ✅ **E3.2** Deploy no Oracle Cloud Always Free (VM ARM, 16/12/2026): Caddy de borda com HTTPS, imagens multi-arquitetura no GHCR, backup diário do banco.
- ✅ **E3.2b** CredPay de verdade na demo publicada (16/12/2026): chave e segredo do webhook no `.env` do servidor, webhook cadastrado; primeira compra paga aprovada. Log mostra por qual caminho cada pagamento foi confirmado (webhook, reconciliação...).
- ✅ **E3.3** Roteiro de QA manual na URL publicada: [docs/QA.md](QA.md), com registro de cada rodada.
- ✅ **E3.4** Monitoramento com Prometheus e Grafana ([DEPLOY.md](DEPLOY.md#monitoramento)): métricas de pagamento, API e servidor; acesso só por túnel SSH.

## Fase 4: depois do MVP (em andamento, sem depender de decisão)

- ✅ **D4.1** Imagens Docker de produção e `compose.prod.yml` com Caddy (HTTPS automático), API e Postgres. Serve para Oracle ou VPS.
- ✅ **T4.2** Testes ponta a ponta com Playwright no fluxo da demo; os mesmos testes geram os prints do README.
- ✅ **P4.3** Produtor cria e publica evento pela tela (tipos de ingresso e lotes).
- ✅ **P4.4** Cancelar evento: estorno em massa dos pedidos pagos, com job e acompanhamento no painel.

Ideias para depois: vários produtores com cadastro · certificado em PDF · login do comprador · cupons · compra para equipe · mapa de assentos.

## Decisões pendentes (com o João)

- ~~Nome do produto~~: **ingressos.dev** (decidido em 13/12/2026).
- ~~Hospedagem~~: **Oracle Cloud Always Free** (decidido em 15/12/2026).
- Spartan UI ou só Tailwind + componentes próprios (o MVP começa com Tailwind + componentes próprios em cima dos tokens; Spartan pode entrar depois).
