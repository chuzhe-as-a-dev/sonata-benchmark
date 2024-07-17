create database if not exists sonata;

create table if not exists sonata.sonata_dummy
(
    `key`      int                                 not null primary key,
    value      int                                 not null,
    updated_at timestamp default CURRENT_TIMESTAMP not null on update CURRENT_TIMESTAMP
);

create table if not exists sonata.test
(
    pk  varchar(256) not null primary key,
    val int          not null
)