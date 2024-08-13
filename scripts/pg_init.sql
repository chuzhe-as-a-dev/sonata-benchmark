-- IMPORTANT: This script should be executed by the same PostgreSQL user that this server use to connect

create table if not exists public.sonata_dummy
(
    key        integer                                            not null primary key,
    value      integer                                            not null,
    updated_at timestamp with time zone default CURRENT_TIMESTAMP not null
);

-- TODO: remove later, and embed it in code
create table if not exists public.test
(
    pk character(256) not null primary key,
    v  integer        not null
);

create extension if not exists pg_sphere;
