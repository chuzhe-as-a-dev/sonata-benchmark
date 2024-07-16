create database sonata;
create table sonata.sonata_dummy
(
    `key`      int                                 not null primary key,
    value      int                                 not null,
    updated_at timestamp default CURRENT_TIMESTAMP not null on update CURRENT_TIMESTAMP
);
