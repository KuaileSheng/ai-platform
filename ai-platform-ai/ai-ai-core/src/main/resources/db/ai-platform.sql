-- ai-learn 最小 schema：配置表 + 运行时表 + 知识库表。
-- 与原平台相比去掉了租户、逻辑删除、版本、任务租约等企业级字段，
-- 保留「配置 -> 运行 -> 引用」的核心数据关系。

create table if not exists ai_provider (
    id            bigserial primary key,
    provider_code varchar(64)  not null unique,
    provider_name varchar(128) not null,
    api_type      varchar(32)  not null default 'openai',
    base_url      varchar(500) not null,
    api_key       text         not null default '',
    default_flag  boolean      not null default true,
    created_at    timestamptz  not null default now()
);

create table if not exists ai_model (
    id                bigserial primary key,
    provider_id       bigint       not null references ai_provider (id) on delete cascade,
    model_id          varchar(128) not null,
    model_name        varchar(128) not null,
    max_output_tokens integer,
    multimodal        boolean      not null default false,
    default_flag      boolean      not null default true,
    created_at        timestamptz  not null default now(),
    unique (provider_id, model_id)
);

create table if not exists ai_expert (
    id               bigserial primary key,
    expert_code      varchar(64)  not null unique,
    expert_name      varchar(128) not null,
    description      varchar(500),
    system_prompt    text,
    provider_code    varchar(64),
    model_name       varchar(128),
    tool_access_mode varchar(16)  not null default 'ALL',
    status           integer      not null default 1,
    created_at       timestamptz  not null default now()
);

create table if not exists ai_expert_tool (
    expert_id bigint      not null references ai_expert (id) on delete cascade,
    tool_code varchar(100) not null,
    primary key (expert_id, tool_code)
);

create table if not exists ai_tool (
    tool_code   varchar(100) primary key,
    tool_name   varchar(128) not null,
    description text,
    schema_json text         not null default '{}',
    status      integer      not null default 1,
    level       varchar(16)  not null default 'READ',
    built_in    boolean      not null default true,
    created_at  timestamptz  not null default now()
);

alter table ai_tool
    add column if not exists level varchar(16) not null default 'READ';

create table if not exists ai_knowledge_base (
    id           bigserial primary key,
    name         varchar(128) not null,
    default_flag boolean      not null default false,
    created_at   timestamptz  not null default now()
);

create table if not exists ai_knowledge_document (
    id         bigserial primary key,
    base_id    bigint       not null references ai_knowledge_base (id) on delete cascade,
    title      varchar(255) not null,
    file_name  varchar(255) not null,
    status     integer      not null default 1,
    created_at timestamptz  not null default now()
);

create table if not exists ai_knowledge_chunk (
    id            bigserial primary key,
    document_id   bigint      not null references ai_knowledge_document (id) on delete cascade,
    chunk_no      integer     not null,
    section_path  varchar(1000),
    content       text        not null,
    search_text   text        not null,
    search_tokens text        not null default '',
    created_at    timestamptz not null default now()
);

create index if not exists idx_ai_chunk_document on ai_knowledge_chunk (document_id, chunk_no);
create index if not exists idx_ai_chunk_tokens on ai_knowledge_chunk using gin (to_tsvector('simple', search_tokens));
create index if not exists idx_ai_chunk_text on ai_knowledge_chunk using gin (to_tsvector('simple', search_text));

create table if not exists ai_chat_session (
    id         bigserial primary key,
    username   varchar(64)  not null,
    title      varchar(255) not null,
    expert_id  bigint references ai_expert (id) on delete set null,
    created_at timestamptz  not null default now(),
    updated_at timestamptz  not null default now()
);
create index if not exists idx_ai_session_user on ai_chat_session (username, updated_at desc);

create table if not exists ai_chat_message (
    id            bigserial primary key,
    session_id    bigint      not null references ai_chat_session (id) on delete cascade,
    role          varchar(16) not null,
    content       text        not null default '',
    model_name    varchar(128),
    error_message varchar(500),
    created_at    timestamptz not null default now()
);
create index if not exists idx_ai_message_session on ai_chat_message (session_id, id);

create table if not exists ai_chat_citation (
    id         bigserial primary key,
    message_id bigint not null references ai_chat_message (id) on delete cascade,
    chunk_id   bigint not null references ai_knowledge_chunk (id) on delete cascade,
    created_at timestamptz not null default now(),
    unique (message_id, chunk_id)
);

insert into ai_knowledge_base (name, default_flag)
select '默认知识库', true
where not exists (select 1 from ai_knowledge_base);

insert into ai_expert (expert_code, expert_name, description, system_prompt, tool_access_mode, status)
values (
    'system.assistant',
    '默认助手',
    '学习项目内置助手，可查询时间和演示订单，并可检索本地知识库。',
    '你是 ai-learn 学习项目里的企业 AI 助手。回答要简洁、准确；不确定时明确说明。',
    'ALL',
    1
)
on conflict (expert_code) do nothing;
