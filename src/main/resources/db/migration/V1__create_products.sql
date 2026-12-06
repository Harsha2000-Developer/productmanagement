-- Product catalog. Prices are USD with two decimals. Products are deactivated, never deleted.
create table products (
    id           uuid                     primary key,
    name         varchar(160)             not null,
    description  varchar(2000),
    price        numeric(12, 2)           not null check (price > 0),
    active       boolean                  not null,
    version      bigint                   not null,
    created_at   timestamp with time zone not null,
    updated_at   timestamp with time zone not null
);

create index ix_products_active_created on products (active, created_at, id);
create index ix_products_name_lower on products (lower(name));

-- Transactional outbox: events saved with the change that caused them, then relayed to Kafka.
create table outbox_messages (
    id            uuid                     primary key,
    topic         varchar(200)             not null,
    message_key   varchar(200)             not null,
    event_type    varchar(200)             not null,
    payload       jsonb                    not null,
    created_at    timestamp with time zone not null,
    published_at  timestamp with time zone,
    attempts      integer                  not null default 0
);

create index ix_outbox_pending on outbox_messages (created_at, id) where published_at is null;
create index ix_outbox_published on outbox_messages (published_at) where published_at is not null;
