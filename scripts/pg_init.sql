create table if not exists public.sonata_dummy
(
    key   integer not null primary key,
    value integer not null
);

create table if not exists public.mtsm_gts
(
    ts     bigint not null,
    setter text   not null
);

create table if not exists public.ticket
(
    partition_id integer not null primary key,
    ticket       bigint  not null
);