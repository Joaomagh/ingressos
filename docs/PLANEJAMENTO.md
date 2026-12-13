# Planejamento técnico do MVP

> Nome do produto ainda em aberto. `ingressos` é o nome provisório do repositório, dos pacotes e da interface.

## Objetivo

Plataforma de ingressos para eventos de tecnologia que usa o **CredPay** como gateway de pagamento (dinheiro fictício), com:

- concorrência correta no último ingresso;
- pedido com prazo (reserva de 10 minutos) e máquina de estados;
- integração de mercado com o CredPay: chave de API, idempotência, webhook assinado (HMAC), estorno e reconciliação;
- vitrine mobile-first e painel do produtor com cara de produto;
- modo demonstração explícito, que nunca quebra.

## Arquitetura

```
frontend/ (Angular 22, Tailwind)  ──HTTP/SSE──▶  backend/ (Spring Boot 4, Java 21)  ──▶  PostgreSQL (Flyway)
                                                     │  ▲
                                   POST /v1/pagamentos │  │ webhook assinado
                                                     ▼  │
                                          CredPay /v1 (já existe)
```

Um repositório só (`backend/` + `frontend/`), um CI. Cada funcionalidade entra como uma fatia vertical (API + tela).

### Backend: pacotes

```
dev.ingressos
├── catalogo     eventos, tipos de ingresso, lotes (leitura pública + seed)
├── pedidos      criação do pedido, reserva de vaga, máquina de estados, jobs de expiração
├── pagamentos   porta GatewayPagamento + adaptador CredPay, webhook, reconciliação, estornos
├── ingressos    emissão, código do QR, check-in
├── produtor     painel: vendas, participantes, check-in
└── comum        erros (ProblemDetail), relógio, configuração, segurança
```

O gateway fica atrás de uma interface (`GatewayPagamento`). O CredPay é um adaptador; outro provedor seria outro adaptador.

## Domínio

| Tabela | Campos principais |
|---|---|
| `produtor` | id, nome, slug |
| `evento` | id, produtor_id, slug, titulo, resumo, descricao, inicio, fim, formato (PRESENCIAL/ONLINE/HIBRIDO), local, cidade, uf, capa_url, situacao (PUBLICADO/CANCELADO) |
| `tipo_ingresso` | id, evento_id, nome, descricao, ordem |
| `lote` | id, tipo_ingresso_id, nome, ordem, preco_centavos, quantidade, ocupados, inicio_vendas, fim_vendas |
| `pedido` | id (UUID), codigo, token_acesso, evento_id, lote_id, quantidade, valor_centavos, comprador_nome, comprador_email, situacao, expira_em, pagamento_id, versao, timestamps |
| `ingresso` | id, pedido_id, codigo (aleatório, vai no QR), titular_nome, situacao (VALIDO/UTILIZADO/CANCELADO), checkin_em |
| `webhook_recebido` | entrega_id (PK), evento, pagamento_id, corpo, recebido_em, processado_em |

### Lote vigente

Calculado **dentro da transação** do pedido: o primeiro lote (por `ordem`) do tipo de ingresso que está no período de vendas e tem saldo. Sem job de "virada de lote".

### Concorrência (último ingresso)

```sql
UPDATE lote SET ocupados = ocupados + :q
 WHERE id = :id AND ocupados + :q <= quantidade
```

Se afetou 0 linhas, o lote esgotou: tenta o próximo lote do mesmo tipo; se não houver, `409 ESGOTADO`. Teste com várias threads disputando as últimas vagas contra PostgreSQL real (Testcontainers).

### Máquina de estados do pedido

```
                ┌─────────── gratuito ───────────┐
                │                                 ▼
criar ─▶ AGUARDANDO_PAGAMENTO ──aprovado──▶ CONFIRMADO ──(evento cancelado)──▶ ESTORNO_PENDENTE ──▶ ESTORNADO
                │        │
                │        └──recusado──▶ RECUSADO          (vaga devolvida)
                └──prazo vence──▶ EXPIRADO                 (vaga devolvida)
                                     │
                                     └──aprovado depois──▶ ESTORNO_PENDENTE ──▶ ESTORNADO
```

Toda transição é um `UPDATE ... WHERE id = ? AND situacao = :esperada`. Assim, o job de expiração, o webhook e a reconciliação podem disputar o mesmo pedido sem liberar a vaga duas vezes: só um vence, os outros viram no-op. **A idempotência fica na transição**, não só na tabela de entregas.

### Por que estornar em vez de honrar quando aprova depois de expirar?

A vaga já voltou para a venda e pode ter sido vendida para outra pessoa. Honrar venderia acima da capacidade. Estornar é a compensação segura e previsível.

## Integração com o CredPay

| Passo | Como |
|---|---|
| Criar pagamento | Grava o pedido **antes** e usa `Idempotency-Key: pedido-<id>`. Se a chamada falhar, o pedido fica sem `pagamento_id` e um job tenta de novo com a mesma chave |
| Webhook | `POST /api/webhooks/credpay`. Confere `CredPay-Assinatura` (HMAC-SHA256 de `"<t>.<corpo>"`, comparação em tempo constante, recusa `t` com mais de 5 min). Grava em `webhook_recebido` por `CredPay-Entrega` (repetido → 200 sem efeito) e aplica a transição |
| Reconciliação | Job consulta `GET /v1/pagamentos/{id}` dos pedidos aguardando há mais de 1 minuto |
| Estorno | Job processa `ESTORNO_PENDENTE` com `POST /v1/pagamentos/{id}/estorno` (singular, sem `Idempotency-Key`: o CredPay é idempotente pelo status, repetir devolve o mesmo estorno) |

Chave e segredo só em variáveis de ambiente (`CREDPAY_API_KEY`, `CREDPAY_WEBHOOK_SECRET`). Sem chave configurada, o backend sobe com um **gateway simulado** (perfil `demo`), que aprova até R$ 1.000 e recusa acima, como o CredPay. Assim a demo local nunca depende de rede.

## Atualização ao vivo

`GET /api/pedidos/{id}/eventos` (SSE): o front recebe a mudança de situação assim que o webhook chega. Fallback: polling a cada 3 s.

## Segurança

- Rotas públicas em **lista fechada**; todo o resto exige autenticação.
- Produtor entra pelo botão "Entrar como produtor demo" (JWT curto). Login real fica para depois.
- Comprador é visitante: acessa o pedido por `token_acesso` (aleatório, 32 bytes) no link.
- Um teste HTTP pela cadeia real de segurança para cada rota de escrita.

## Frontend

- Angular 22 standalone + signals, Tailwind v4 com **tokens** (cor, tipografia, espaço, cantos) em CSS, tema claro e escuro.
- Rotas: `/` vitrine · `/eventos/:slug` · `/checkout/:pedidoId` · `/pedidos/:id` (acompanhamento + ingressos com QR) · `/produtor` (painel) · `/produtor/checkin`.
- Estados de produto: skeleton, estado vazio com ação, toasts, transições de 150–200 ms, dinheiro e datas em pt-BR.
- Selo "Modo demonstração — nenhum valor é cobrado" sempre visível.

## Infra

- Docker Compose local: PostgreSQL.
- CI: `mvn -B verify` (com Testcontainers) e `npm ci`, `ng build`, `ng test`.
- Hospedagem: decidir entre Oracle Cloud Always Free ou VPS barata (servidor não pode dormir).

## Ordem de execução

Ver [BACKLOG.md](BACKLOG.md).
