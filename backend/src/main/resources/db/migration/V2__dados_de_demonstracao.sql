-- Eventos e produtores FICTÍCIOS para o modo demonstração.
-- As datas são relativas ao momento da migração para a vitrine nunca nascer vazia.

insert into produtor (nome, slug) values
    ('Coletivo Byte Nordeste', 'coletivo-byte-nordeste'),
    ('Laboratório Aberto de Software', 'laboratorio-aberto');

-- 1. Conferência paga: passe completo acima de R$ 1.000 no lote atual demonstra a recusa do CredPay
insert into evento (produtor_id, slug, titulo, resumo, descricao, categoria, formato, local_nome, cidade, uf, inicio, fim)
values (1, 'conferencia-arquitetura-em-producao',
        'Conferência Arquitetura em Produção',
        'Dois dias sobre sistemas que aguentam o tráfego de verdade: mensageria, observabilidade e resiliência.',
        'Palestras e painéis com quem opera sistemas grandes no dia a dia. Trilhas de arquitetura, dados e plataforma, com espaço para networking e estandes de comunidades.',
        'Conferência', 'PRESENCIAL', 'Centro de Eventos (fictício)', 'Fortaleza', 'CE',
        date_trunc('day', now()) + interval '45 days' + interval '12 hours',
        date_trunc('day', now()) + interval '46 days' + interval '21 hours');

-- 2. Workshop pago com virada de lote: o primeiro lote já esgotou
insert into evento (produtor_id, slug, titulo, resumo, descricao, categoria, formato, local_nome, cidade, uf, inicio, fim)
values (1, 'workshop-spring-boot-do-zero-ao-deploy',
        'Workshop: Spring Boot do zero ao deploy',
        'Uma tarde mão na massa: API, banco, testes com Testcontainers e deploy.',
        'Traga seu notebook com Java 21. Vamos construir uma API do zero, escrever testes de verdade e publicar no fim da tarde. Turma pequena para dar tempo de tirar dúvidas.',
        'Workshop', 'PRESENCIAL', 'Hub de Inovação (fictício)', 'Fortaleza', 'CE',
        date_trunc('day', now()) + interval '12 days' + interval '17 hours',
        date_trunc('day', now()) + interval '12 days' + interval '22 hours');

-- 3. Meetup gratuito
insert into evento (produtor_id, slug, titulo, resumo, descricao, categoria, formato, local_nome, cidade, uf, inicio, fim)
values (1, 'meetup-java-e-cafe-12',
        'Meetup Java & Café #12',
        'Duas palestras curtas, café e conversa sobre o ecossistema Java.',
        'Encontro mensal da comunidade. Nesta edição: virtual threads na prática e como escrever testes que não quebram à toa.',
        'Meetup', 'PRESENCIAL', 'Auditório parceiro (fictício)', 'Fortaleza', 'CE',
        date_trunc('day', now()) + interval '6 days' + interval '22 hours',
        date_trunc('day', now()) + interval '7 days' + interval '1 hour');

-- 4. Live online gratuita
insert into evento (produtor_id, slug, titulo, resumo, descricao, categoria, formato, inicio, fim)
values (2, 'live-observabilidade-na-pratica',
        'Live: Observabilidade na prática',
        'Logs, métricas e traces sem complicar: do primeiro dashboard ao alerta útil.',
        'Transmissão ao vivo com perguntas no chat. O link chega no e-mail do ingresso.',
        'Live', 'ONLINE', date_trunc('day', now()) + interval '3 days' + interval '23 hours',
        date_trunc('day', now()) + interval '4 days' + interval '1 hour');

-- 5. Curso online pago
insert into evento (produtor_id, slug, titulo, resumo, descricao, categoria, formato, inicio, fim)
values (2, 'angular-moderno-signals-na-pratica',
        'Angular moderno: signals na prática',
        'Três noites para sair do RxJS para tudo e entender signals, componentes standalone e o novo controle de fluxo.',
        'Aulas ao vivo com gravação disponível por 30 dias. Exercícios entre as aulas e um projeto final.',
        'Curso', 'ONLINE', date_trunc('day', now()) + interval '20 days' + interval '22 hours',
        date_trunc('day', now()) + interval '22 days' + interval '23 hours 59 minutes');

-- 6. Imersão híbrida
insert into evento (produtor_id, slug, titulo, resumo, descricao, categoria, formato, local_nome, cidade, uf, inicio, fim)
values (2, 'imersao-cloud-para-devs',
        'Imersão Cloud para Devs',
        'Um sábado inteiro sobre containers, filas e custos na nuvem, presencial ou online.',
        'Laboratórios guiados e um estudo de caso de migração. Participação presencial com vagas limitadas ou online.',
        'Imersão', 'HIBRIDO', 'Espaço de coworking (fictício)', 'São Paulo', 'SP',
        date_trunc('day', now()) + interval '30 days' + interval '12 hours',
        date_trunc('day', now()) + interval '30 days' + interval '21 hours');

-- Agenda
insert into atividade (evento_id, inicio, titulo, palestrante)
select 1, e.inicio + x.desloc, x.titulo, x.palestrante
from evento e,
     (values (interval '0 hours',  'Abertura e boas-vindas', null),
             (interval '1 hours',  'Mensageria sem medo: filas, outbox e retentativas', 'Ana Ribeiro'),
             (interval '2 hours',  'Observabilidade que ajuda às 3 da manhã', 'Bruno Sales'),
             (interval '4 hours',  'Painel: o que aprendemos derrubando produção', null),
             (interval '24 hours', 'Arquitetura evolutiva em times pequenos', 'Carla Nunes'),
             (interval '26 hours', 'Custos na nuvem: a conta que ninguém olha', 'Diego Moura')) as x(desloc, titulo, palestrante)
where e.id = 1;

insert into atividade (evento_id, inicio, titulo, palestrante)
select 3, e.inicio + x.desloc, x.titulo, x.palestrante
from evento e,
     (values (interval '0 minutes',  'Virtual threads na prática', 'Elisa Prado'),
             (interval '45 minutes', 'Testes que não quebram à toa', 'Felipe Rocha'),
             (interval '90 minutes', 'Café e networking', null)) as x(desloc, titulo, palestrante)
where e.id = 3;

-- Tipos de ingresso
insert into tipo_ingresso (evento_id, nome, descricao, ordem, limite_por_pedido) values
    (1, 'Passe completo', 'Os dois dias, todas as trilhas', 1, 5),
    (1, 'Dia 1', 'Somente o primeiro dia', 2, 5),
    (2, 'Inscrição', 'Vaga na turma presencial', 1, 2),
    (3, 'Inscrição gratuita', 'Entrada livre, vagas limitadas', 1, 2),
    (4, 'Inscrição gratuita', 'Acesso à transmissão', 1, 1),
    (5, 'Curso completo', 'Três aulas ao vivo + gravações', 1, 3),
    (6, 'Presencial', 'Laboratórios no local', 1, 3),
    (6, 'Online', 'Transmissão e laboratórios remotos', 2, 3);

-- Lotes (preços em centavos). ocupados = vagas já vendidas na demonstração.
insert into lote (tipo_ingresso_id, nome, ordem, preco_centavos, quantidade, ocupados, inicio_vendas, fim_vendas) values
    (1, 'Early bird', 1,  89000,  40, 40, now() - interval '30 days', now() + interval '44 days'),
    (1, '1º lote',    2, 129000, 120, 37, now() - interval '30 days', now() + interval '44 days'),
    (1, '2º lote',    3, 149000, 120,  0, now() - interval '30 days', now() + interval '44 days'),
    (2, 'Lote único', 1,  49000, 150, 58, now() - interval '30 days', now() + interval '44 days'),
    (3, '1º lote',    1,   9900,  10, 10, now() - interval '20 days', now() + interval '11 days'),
    (3, '2º lote',    2,  14900,  20, 17, now() - interval '20 days', now() + interval '11 days'),
    (4, 'Gratuito',   1,      0,  60, 41, now() - interval '10 days', now() + interval '6 days'),
    (5, 'Gratuito',   1,      0, 500, 212, now() - interval '10 days', now() + interval '3 days'),
    (6, 'Lote promocional', 1, 19900, 50, 23, now() - interval '10 days', now() + interval '19 days'),
    (7, 'Lote único', 1,  34900,  30, 12, now() - interval '10 days', now() + interval '29 days'),
    (8, 'Lote único', 1,  14900, 300, 64, now() - interval '10 days', now() + interval '29 days');
