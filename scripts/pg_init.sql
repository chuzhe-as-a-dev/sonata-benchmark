select 'create database sonata'
where not exists (select * from pg_database where datname = 'sonata');
\gexec

\c sonata

create table if not exists public.sonata_dummy
(
    key        integer                                            not null primary key,
    value      integer                                            not null,
    updated_at timestamp with time zone default CURRENT_TIMESTAMP not null
);

create table if not exists public.test
(
    pk character(256) not null primary key,
    v  integer        not null
);

create schema if not exists epoxy_hotel;
create extension if not exists pg_sphere;
