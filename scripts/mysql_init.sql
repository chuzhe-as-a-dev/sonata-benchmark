create database if not exists sonata;

create table if not exists sonata.sonata_dummy
(
    `key` int not null primary key,
    value int not null
);

create table if not exists sonata.mtsm_gts
(
    ts     bigint not null,
    setter text   not null
);

create table if not exists sonata.ticket
(
    partition_id int    not null primary key,
    ticket       bigint not null
);