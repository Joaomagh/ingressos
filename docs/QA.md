# Roteiro de QA manual

Conferência rápida (uns 15 minutos) da demo publicada, depois de cada deploy ou antes de mostrar o projeto para alguém. Os testes E2E cobrem os mesmos fluxos no CI; este roteiro prova que eles funcionam **na URL de verdade**, com HTTPS, Caddy, banco de produção e CredPay real.

**URL:** https://ingressos.138-2-243-253.sslip.io
**Pagamentos:** fictícios via CredPay. Até R$ 1.000 são aprovados; acima disso, recusados.

Marque cada item. Se algum falhar, anote o passo, o que apareceu e a hora (os logs do servidor usam UTC).

> Use nomes e e-mails inventados (ex.: `QA Teste`, `qa@exemplo.com`). Não cancele os eventos de exemplo: crie um evento só para o teste do cancelamento (passo 6).

## 1. Básico

- [ ] O site abre com cadeado (HTTPS) e sem aviso de certificado.
- [ ] `http://` (sem s) redireciona para `https://`.
- [ ] A faixa "Modo demonstração" aparece no topo.
- [ ] A vitrine lista os 6 eventos de exemplo, com data, tipo e preço.
- [ ] A busca filtra (digite `Java`) e os filtros Presenciais / Online / Gratuitos funcionam.
- [ ] O botão de tema alterna claro e escuro.
- [ ] No celular (ou janela estreita) o layout não quebra.

## 2. Compra gratuita

Evento: **Live: Observabilidade na prática**.

- [ ] Escolher o ingresso gratuito → **Garantir inscrição**.
- [ ] Enviar o checkout vazio mostra erro em Nome e E-mail.
- [ ] Preenchido, o pedido abre já **Confirmado**, com QR code e código `ING-...`.

## 3. Compra paga aprovada

Evento: **Conferência Arquitetura em Produção**, ingresso **Dia 1 (R$ 490)**.

- [ ] O checkout mostra o contador da reserva (10 min).
- [ ] Depois de **Pagar**, a página do pedido abre como "Aguardando" e vira **Confirmado sozinha**, sem recarregar (atualização ao vivo).
- [ ] Aparece "Aprovado · R$ 490,00" e o ingresso com QR code.
- [ ] **Guarde o código `ING-...`**: ele é usado no check-in (passo 5).
- [ ] Recarregar a página mantém o pedido (o link é a chave de acesso).

## 4. Compra paga recusada

Mesmo evento, ingresso **Passe completo (R$ 1.290)**.

- [ ] O pedido termina em **Pagamento recusado**, sem ingresso emitido.
- [ ] Aparece o botão **Tentar de novo**.

## 5. Painel do produtor e check-in

- [ ] Abrir `/produtor` sem login leva para a tela de entrar.
- [ ] **Sou produtor → Entrar como produtor demo** abre o painel com os indicadores.
- [ ] A venda do passo 3 aparece nas vendas da Conferência (por lote) e na lista de participantes.
- [ ] **Check-in** da Conferência: digitar o código `ING-...` do passo 3 → **Entrada liberada**, com o nome do comprador.
- [ ] Digitar o mesmo código de novo → **Entrada negada**, com o horário do primeiro uso.
- [ ] Um código inventado é recusado.
- [ ] (Opcional, no celular) a câmera lê o QR code da tela do pedido.

## 6. Criar e cancelar um evento

- [ ] **Novo evento → Publicar evento** vazio marca os campos obrigatórios.
- [ ] Criar um evento `QA <data de hoje>` com um ingresso de R$ 25,00 / 40 vagas e um segundo lote de R$ 35. Ele abre publicado e aparece na busca da vitrine.
- [ ] Comprar 1 ingresso desse evento (aprovado, abaixo de R$ 1.000) e guardar o link do pedido.
- [ ] No painel do evento: **Cancelar evento…** → o botão **Cancelar e estornar** só libera depois de escrever o motivo.
- [ ] Depois de confirmar: "Evento cancelado" e, em até ~1 minuto, **1 de 1 estornos concluídos**. O link de check-in some.
- [ ] O link do pedido mostra "Este evento foi cancelado pelo produtor", o motivo e **Cancelado e estornado**.

## 7. Servidor (opcional, pelo SSH)

```bash
cd /opt/ingressos
docker compose -f compose.prod.yml ps                                   # tudo Up / healthy
docker compose -f compose.prod.yml logs api | grep Gateway              # "CredPay em https://..."
docker compose -f compose.prod.yml logs api | grep -E "via |Webhook"    # pedidos do roteiro com (via webhook)
```

- [ ] Os pedidos dos passos 3, 4 e 6 aparecem com `(via webhook)`. `(via reconciliação)` indica que o webhook não chegou: investigar.
- [ ] Nenhum `ERROR` novo no log durante o roteiro.

## Registro

| Data | Versão (commit) | Quem | Resultado | Observações |
|---|---|---|---|---|
| 17/12/2026 | eae0e14 | Claude (Playwright, passos 1–6) + João (passo 7) | ✅ Passou | Pedidos: grátis AP7H-UDF6; aprovado KFNG-76NK; recusado N243-QSKN; evento de QA "QA 17/12/2026 4980" criado, compra 4EAW-9SBU aprovada e estornada no cancelamento. Todos confirmados "via webhook" no log; estorno "via estorno" + webhook. Nenhum ERROR. |
