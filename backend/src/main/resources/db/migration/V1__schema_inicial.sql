create table produtor (
    id         bigint generated always as identity primary key,
    nome       varchar(120) not null,
    slug       varchar(80)  not null unique,
    criado_em  timestamptz  not null default now()
);

create table evento (
    id           bigint generated always as identity primary key,
    produtor_id  bigint       not null references produtor (id),
    slug         varchar(120) not null unique,
    titulo       varchar(160) not null,
    resumo       varchar(300) not null,
    descricao    text         not null,
    categoria    varchar(40)  not null,
    formato      varchar(12)  not null check (formato in ('PRESENCIAL', 'ONLINE', 'HIBRIDO')),
    local_nome   varchar(160),
    cidade       varchar(80),
    uf           char(2),
    inicio       timestamptz  not null,
    fim          timestamptz  not null,
    capa_url     varchar(500),
    situacao     varchar(12)  not null default 'PUBLICADO' check (situacao in ('PUBLICADO', 'CANCELADO')),
    criado_em    timestamptz  not null default now(),
    check (fim > inicio)
);

create index evento_inicio_idx on evento (inicio);

create table atividade (
    id          bigint generated always as identity primary key,
    evento_id   bigint       not null references evento (id),
    inicio      timestamptz  not null,
    titulo      varchar(160) not null,
    palestrante varchar(120)
);

create index atividade_evento_idx on atividade (evento_id, inicio);

create table tipo_ingresso (
    id                bigint generated always as identity primary key,
    evento_id         bigint       not null references evento (id),
    nome              varchar(80)  not null,
    descricao         varchar(300),
    ordem             int          not null,
    limite_por_pedido int          not null default 5 check (limite_por_pedido between 1 and 10)
);

create index tipo_ingresso_evento_idx on tipo_ingresso (evento_id, ordem);

-- A coluna "ocupados" soma pedidos aguardando pagamento e confirmados.
-- O check garante no banco que nunca se vende acima da quantidade.
create table lote (
    id               bigint generated always as identity primary key,
    tipo_ingresso_id bigint      not null references tipo_ingresso (id),
    nome             varchar(60) not null,
    ordem            int         not null,
    preco_centavos   int         not null check (preco_centavos >= 0),
    quantidade       int         not null check (quantidade > 0),
    ocupados         int         not null default 0,
    inicio_vendas    timestamptz not null,
    fim_vendas       timestamptz not null,
    check (ocupados >= 0 and ocupados <= quantidade),
    check (fim_vendas > inicio_vendas)
);

create index lote_tipo_idx on lote (tipo_ingresso_id, ordem);

create table pedido (
    id                    uuid         primary key,
    codigo                varchar(12)  not null unique,
    token_acesso          varchar(64)  not null unique,
    evento_id             bigint       not null references evento (id),
    lote_id               bigint       not null references lote (id),
    quantidade            int          not null check (quantidade between 1 and 10),
    valor_centavos        int          not null check (valor_centavos >= 0),
    comprador_nome        varchar(120) not null,
    comprador_email       varchar(160) not null,
    situacao              varchar(24)  not null check (situacao in (
                              'AGUARDANDO_PAGAMENTO', 'CONFIRMADO', 'RECUSADO', 'EXPIRADO',
                              'ESTORNO_PENDENTE', 'ESTORNADO')),
    expira_em             timestamptz,
    pagamento_id          varchar(80),
    tentativas_pagamento  int          not null default 0,
    chave_idempotencia    varchar(80)  unique,
    motivo                varchar(200),
    criado_em             timestamptz  not null default now(),
    atualizado_em         timestamptz  not null default now()
);

create index pedido_situacao_idx on pedido (situacao, expira_em);
create index pedido_evento_idx on pedido (evento_id, situacao);
create unique index pedido_pagamento_idx on pedido (pagamento_id) where pagamento_id is not null;

create table ingresso (
    id            bigint generated always as identity primary key,
    pedido_id     uuid         not null references pedido (id),
    codigo        varchar(40)  not null unique,
    titular_nome  varchar(120) not null,
    situacao      varchar(12)  not null default 'VALIDO' check (situacao in ('VALIDO', 'UTILIZADO', 'CANCELADO')),
    checkin_em    timestamptz,
    criado_em     timestamptz  not null default now()
);

create index ingresso_pedido_idx on ingresso (pedido_id);

-- Inbox de webhooks: a chave é o id da entrega do CredPay (CredPay-Entrega).
create table webhook_recebido (
    entrega_id    varchar(100) primary key,
    evento        varchar(40)  not null,
    pagamento_id  varchar(80),
    corpo         text         not null,
    recebido_em   timestamptz  not null default now(),
    processado_em timestamptz
);
