-- Cancelamento de evento: pedidos gratuitos e reservas em aberto viram CANCELADO;
-- pedidos pagos seguem para ESTORNO_PENDENTE e o job devolve o dinheiro.
alter table pedido drop constraint pedido_situacao_check;
alter table pedido add constraint pedido_situacao_check check (situacao in (
    'AGUARDANDO_PAGAMENTO', 'CONFIRMADO', 'RECUSADO', 'EXPIRADO',
    'ESTORNO_PENDENTE', 'ESTORNADO', 'CANCELADO'));

alter table evento add column cancelado_em        timestamptz;
alter table evento add column motivo_cancelamento varchar(300);
