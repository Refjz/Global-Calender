-- Kalender bareng: storage for end-to-end encrypted shared calendars.
--
-- There are no user accounts. A calendar is opened with two values the app derives from the
-- invite code: its id and an access token. The server keeps only a hash of the token, and item
-- bodies are AES-GCM ciphertext, so nobody with database access can read names or events.
--
-- The tables live in a schema the Data API does not expose. The four public.kg_* functions are
-- the whole API. They are SECURITY DEFINER on purpose: each one checks the token itself.

create schema if not exists kalender;
revoke all on schema kalender from public;

create table kalender.calendars (
    id          text primary key check (id ~ '^[0-9a-f]{64}$'),
    access_hash bytea not null,
    owner_hash  bytea not null,
    -- Counts up with every write; clients ask for "everything after rev N".
    rev         bigint not null default 0,
    created_at  timestamptz not null default now()
);
create index calendars_created_at on kalender.calendars (created_at);

create table kalender.items (
    calendar_id text not null references kalender.calendars (id) on delete cascade,
    id          uuid not null,
    -- null = deleted. The row stays so other phones learn about the deletion.
    body        text check (length(body) <= 16384),
    rev         bigint not null,
    primary key (calendar_id, id)
);
create index items_by_rev on kalender.items (calendar_id, rev);

alter table kalender.calendars enable row level security;
alter table kalender.items enable row level security;

-- PostgREST turns SQLSTATE PTxyz into HTTP status xyz.
create function kalender.fail(status text, message text) returns void
language plpgsql set search_path = '' as $$
begin
    raise exception using errcode = 'PT' || status, message = message;
end $$;

create function public.kg_create(p_id text, p_access text, p_owner text) returns void
language plpgsql security definer set search_path = '' as $$
begin
    if p_id !~ '^[0-9a-f]{64}$' or p_access !~ '^[0-9a-f]{64}$' or p_owner !~ '^[0-9a-f]{64}$' then
        perform kalender.fail('400', 'bad request');
    end if;
    -- A brake on someone filling the database with junk; far above normal use.
    if (select count(*) from kalender.calendars where created_at > now() - interval '1 hour') >= 300 then
        perform kalender.fail('429', 'too many new calendars');
    end if;
    insert into kalender.calendars (id, access_hash, owner_hash)
    values (p_id, sha256(convert_to(p_access, 'UTF8')), sha256(convert_to(p_owner, 'UTF8')))
    on conflict (id) do nothing;
    -- Repeating the same create (lost reply) is fine; claiming someone else's id is not.
    if not exists (
        select 1 from kalender.calendars
        where id = p_id and access_hash = sha256(convert_to(p_access, 'UTF8'))
          and owner_hash = sha256(convert_to(p_owner, 'UTF8'))
    ) then
        perform kalender.fail('409', 'already exists');
    end if;
end $$;

-- Items changed after p_since, oldest change first. "rev" is where the next pull continues.
create function public.kg_pull(p_id text, p_access text, p_since bigint default 0) returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare
    page constant int := 500;
    result jsonb;
begin
    if not exists (
        select 1 from kalender.calendars where id = p_id and access_hash = sha256(convert_to(p_access, 'UTF8'))
    ) then
        perform kalender.fail('404', 'no such calendar');
    end if;
    select jsonb_build_object(
        'items', coalesce(jsonb_agg(jsonb_build_object('id', i.id, 'body', i.body, 'rev', i.rev) order by i.rev), '[]'::jsonb),
        'rev', coalesce(max(i.rev), p_since),
        'more', count(*) = page
    ) into result
    from (
        select id, body, rev from kalender.items
        where calendar_id = p_id and rev > p_since order by rev limit page
    ) i;
    return result;
end $$;

-- Saves [{"id": uuid, "body": text or null}]. The last write to an item wins.
create function public.kg_push(p_id text, p_access text, p_items jsonb) returns void
language plpgsql security definer set search_path = '' as $$
declare
    r bigint;
    item jsonb;
begin
    -- The row lock makes writers take turns, so a reader can never see rev 8 before rev 7 exists.
    select rev into r from kalender.calendars
    where id = p_id and access_hash = sha256(convert_to(p_access, 'UTF8')) for update;
    if not found then
        perform kalender.fail('404', 'no such calendar');
    end if;
    if jsonb_typeof(p_items) is distinct from 'array' or jsonb_array_length(p_items) > 100 then
        perform kalender.fail('400', 'bad request');
    end if;
    for item in select * from jsonb_array_elements(p_items) loop
        if length(item ->> 'body') > 16384 then
            perform kalender.fail('413', 'item too large');
        end if;
        r := r + 1;
        insert into kalender.items (calendar_id, id, body, rev)
        values (p_id, (item ->> 'id')::uuid, item ->> 'body', r)
        on conflict (calendar_id, id) do update set body = excluded.body, rev = excluded.rev;
    end loop;
    update kalender.calendars set rev = r where id = p_id;
    -- Deletions always go through, or a full calendar could never be emptied.
    if exists (select 1 from jsonb_array_elements(p_items) e where e ->> 'body' is not null)
       and (select count(*) > 5000 or coalesce(sum(length(body)), 0) > 2000000 from kalender.items where calendar_id = p_id) then
        perform kalender.fail('413', 'calendar is full');
    end if;
end $$;

-- Only the phone that made the calendar holds the owner token.
create function public.kg_delete(p_id text, p_owner text) returns void
language plpgsql security definer set search_path = '' as $$
begin
    delete from kalender.calendars where id = p_id and owner_hash = sha256(convert_to(p_owner, 'UTF8'));
    if not found then
        perform kalender.fail('404', 'no such calendar');
    end if;
end $$;

revoke execute on function
    public.kg_create(text, text, text), public.kg_pull(text, text, bigint),
    public.kg_push(text, text, jsonb), public.kg_delete(text, text)
from public, authenticated;
grant execute on function
    public.kg_create(text, text, text), public.kg_pull(text, text, bigint),
    public.kg_push(text, text, jsonb), public.kg_delete(text, text)
to anon;
