create database sonata;
\c sonata;
create table sonata_dummy
(
    key        integer                                            not null primary key,
    value      integer                                            not null,
    updated_at timestamp with time zone default CURRENT_TIMESTAMP not null
);
create schema epoxy_hotel;
create extension pg_sphere;
