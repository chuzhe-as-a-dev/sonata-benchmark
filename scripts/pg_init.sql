-- IMPORTANT: This script should be executed by the same PostgreSQL user that this server use to connect

create table if not exists public.sonata_dummy
(
    key   integer not null primary key,
    value integer not null
);

create extension if not exists pg_sphere;
