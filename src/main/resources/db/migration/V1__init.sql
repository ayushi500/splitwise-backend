create table users (
    id            bigserial primary key,
    name          varchar(100)  not null,
    email         varchar(255)  not null unique,
    password_hash varchar(100)  not null,
    created_at    timestamptz   not null default now()
);

create table expense_groups (
    id          bigserial primary key,
    name        varchar(100) not null,
    description varchar(500),
    created_by  bigint       not null references users (id),
    created_at  timestamptz  not null default now()
);

create table group_members (
    id        bigserial primary key,
    group_id  bigint      not null references expense_groups (id) on delete cascade,
    user_id   bigint      not null references users (id),
    role      varchar(20) not null,
    joined_at timestamptz not null default now(),
    constraint uq_group_member unique (group_id, user_id)
);
create index idx_group_members_user on group_members (user_id);

create table expenses (
    id          bigserial primary key,
    group_id    bigint         not null references expense_groups (id) on delete cascade,
    description varchar(255)   not null,
    amount      numeric(19, 2) not null check (amount > 0),
    paid_by     bigint         not null references users (id),
    split_type  varchar(20)    not null,
    created_by  bigint         not null references users (id),
    created_at  timestamptz    not null default now(),
    updated_at  timestamptz    not null default now(),
    deleted     boolean        not null default false,
    version     bigint         not null default 0
);
create index idx_expenses_group_created on expenses (group_id, created_at desc);
create index idx_expenses_paid_by on expenses (paid_by);

create table expense_splits (
    id         bigserial primary key,
    expense_id bigint         not null references expenses (id) on delete cascade,
    user_id    bigint         not null references users (id),
    amount     numeric(19, 2) not null check (amount >= 0),
    constraint uq_expense_split unique (expense_id, user_id)
);
create index idx_splits_user on expense_splits (user_id);

create table settlements (
    id         bigserial primary key,
    group_id   bigint         not null references expense_groups (id) on delete cascade,
    payer_id   bigint         not null references users (id),
    payee_id   bigint         not null references users (id),
    amount     numeric(19, 2) not null check (amount > 0),
    note       varchar(255),
    created_by bigint         not null references users (id),
    created_at timestamptz    not null default now(),
    constraint chk_settlement_distinct check (payer_id <> payee_id)
);
create index idx_settlements_group_created on settlements (group_id, created_at desc);

-- Running net balance per member per group. Positive = is owed money, negative = owes money.
create table member_balances (
    id       bigserial primary key,
    group_id bigint         not null references expense_groups (id) on delete cascade,
    user_id  bigint         not null references users (id),
    balance  numeric(19, 2) not null default 0,
    version  bigint         not null default 0,
    constraint uq_member_balance unique (group_id, user_id)
);
create index idx_member_balances_user on member_balances (user_id);

create table activity_log (
    id          bigserial primary key,
    group_id    bigint        not null references expense_groups (id) on delete cascade,
    actor_id    bigint        not null references users (id),
    action      varchar(40)   not null,
    entity_type varchar(30)   not null,
    entity_id   bigint,
    details     varchar(1000),
    created_at  timestamptz   not null default now()
);
create index idx_activity_group_created on activity_log (group_id, created_at desc);

create table idempotency_keys (
    id           bigserial primary key,
    user_id      bigint       not null references users (id),
    idem_key     varchar(100) not null,
    group_id     bigint       not null,
    expense_id   bigint       not null references expenses (id) on delete cascade,
    request_hash varchar(64)  not null,
    created_at   timestamptz  not null default now(),
    constraint uq_idempotency unique (user_id, idem_key)
);
