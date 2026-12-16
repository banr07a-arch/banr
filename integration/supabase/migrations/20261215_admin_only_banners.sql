-- BANR Super Admin WEB-ONLY Banner Prerequisites Migration (FOR REVIEW ONLY - NOT APPLIED)
-- Scope: Admin-only owner verification, audit logging, home_banners table/RLS,
--        banr-banners storage bucket policies, and audited banner RPCs.
-- Deferred: Provider Portal onboarding, patient account status, support requests,
--           appointments, and token queue integrations are intentionally excluded.

begin;

create schema if not exists banr_private;
revoke all on schema banr_private from public;
grant usage on schema banr_private to authenticated;

-- 1. Super Admin Registry (Private, zero direct client access, zero seeded real emails/passwords)
create table if not exists banr_private.super_admins (
  user_id uuid primary key references auth.users(id) on delete cascade,
  email text not null unique,
  role text not null default 'super_admin' check (role = 'super_admin'),
  is_active boolean not null default true,
  created_at timestamptz not null default now()
);

alter table banr_private.super_admins enable row level security;
revoke all on banr_private.super_admins from public, anon, authenticated;

-- Operator Note (Manual Post-Review Step Only):
-- After the owner creates/verifies their Supabase Auth account via the supported sign-in flow,
-- link that specific verified Auth user UUID in Supabase SQL Editor:
--   insert into banr_private.super_admins (user_id, email)
--   select id, email from auth.users
--   where id = '<VERIFIED_OWNER_AUTH_UUID>' and email_confirmed_at is not null
--   on conflict (user_id) do update set email = excluded.email, is_active = true;

-- 2. Admin Audit Log (Private, append-only via security definer RPCs)
create table if not exists banr_private.admin_audit_logs (
  id uuid primary key default gen_random_uuid(),
  actor_id uuid not null references auth.users(id),
  action text not null,
  target_table text not null,
  target_id text not null,
  before_data jsonb,
  after_data jsonb,
  created_at timestamptz not null default now()
);

alter table banr_private.admin_audit_logs enable row level security;
revoke all on banr_private.admin_audit_logs from public, anon, authenticated;

-- 3. Server-Side Super Admin Authorization Helpers
create or replace function banr_private.is_super_admin()
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1
    from banr_private.super_admins sa
    join auth.users u on u.id = sa.user_id
    where sa.user_id = auth.uid()
      and auth.uid() is not null
      and sa.is_active = true
      and sa.role = 'super_admin'
      and u.email_confirmed_at is not null
      and (u.banned_until is null or u.banned_until <= now())
      and lower(sa.email) = lower(u.email)
  );
$$;

create or replace function banr_private.require_super_admin()
returns uuid
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
  v_actor uuid := auth.uid();
begin
  if not banr_private.is_super_admin() then
    raise exception 'Super Admin authorization required.' using errcode = '42501';
  end if;
  return v_actor;
end;
$$;

create or replace function banr_private.write_admin_audit(
  p_actor uuid,
  p_action text,
  p_target_table text,
  p_target_id text,
  p_before jsonb,
  p_after jsonb
)
returns void
language sql
security definer
set search_path = ''
as $$
  insert into banr_private.admin_audit_logs (
    actor_id, action, target_table, target_id, before_data, after_data
  )
  values (
    p_actor, p_action, p_target_table, p_target_id, p_before, p_after
  );
$$;

-- 4. Home Banners Table & Strict Published-Only Public Read RLS
create table if not exists public.home_banners (
  id uuid primary key default gen_random_uuid(),
  title text not null check (length(trim(title)) between 1 and 120),
  description text not null default '' check (length(description) <= 280),
  image_url text check (
    image_url is null or (
      image_url ~ '^https://[a-zA-Z0-9.-]+(:[0-9]+)?/.*$'
      and image_url !~* '^https://(localhost|127\.|0\.0\.0\.0|10\.|192\.168\.|172\.(1[6-9]|2[0-9]|3[0-1])\.|\[?::1\]?)'
    )
  ),
  storage_path text check (
    storage_path is null or storage_path ~ '^banners/[0-9]{4}/[a-z0-9-]+\.(png|jpg|jpeg|webp)$'
  ),
  sponsored boolean not null default false,
  sort_order integer not null default 0 check (sort_order >= 0),
  is_published boolean not null default false,
  starts_at timestamptz,
  ends_at timestamptz check (ends_at is null or starts_at is null or ends_at > starts_at),
  updated_at timestamptz not null default now(),
  updated_by uuid references auth.users(id) on delete set null
);

create index if not exists home_banners_sort_idx
  on public.home_banners (is_published, sort_order, updated_at desc);

alter table public.home_banners enable row level security;
revoke all on public.home_banners from public, anon, authenticated;
grant select on public.home_banners to anon, authenticated;

drop policy if exists home_banners_public_read on public.home_banners;
create policy home_banners_public_read
  on public.home_banners
  for select
  to anon, authenticated
  using (
    is_published = true
    and (starts_at is null or starts_at <= now())
    and (ends_at is null or ends_at > now())
  );

-- 5. Banner Image Storage Bucket & Admin-Only Write RLS
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values (
  'banr-banners',
  'banr-banners',
  true,
  2097152,
  array['image/png', 'image/jpeg', 'image/webp']
)
on conflict (id) do update
  set public = true,
      file_size_limit = 2097152,
      allowed_mime_types = array['image/png', 'image/jpeg', 'image/webp'];

drop policy if exists banr_banners_public_select on storage.objects;
create policy banr_banners_public_select
  on storage.objects
  for select
  to anon, authenticated
  using (bucket_id = 'banr-banners');

drop policy if exists banr_banners_admin_insert on storage.objects;
create policy banr_banners_admin_insert
  on storage.objects
  for insert
  to authenticated
  with check (
    bucket_id = 'banr-banners'
    and name ~ '^banners/[0-9]{4}/[a-z0-9-]+\.(png|jpg|jpeg|webp)$'
    and banr_private.is_super_admin()
  );

drop policy if exists banr_banners_admin_update on storage.objects;
create policy banr_banners_admin_update
  on storage.objects
  for update
  to authenticated
  using (
    bucket_id = 'banr-banners'
    and banr_private.is_super_admin()
  )
  with check (
    bucket_id = 'banr-banners'
    and name ~ '^banners/[0-9]{4}/[a-z0-9-]+\.(png|jpg|jpeg|webp)$'
    and banr_private.is_super_admin()
  );

drop policy if exists banr_banners_admin_delete on storage.objects;
create policy banr_banners_admin_delete
  on storage.objects
  for delete
  to authenticated
  using (
    bucket_id = 'banr-banners'
    and banr_private.is_super_admin()
  );

-- 6. Public Admin-Only Banner RPCs (Server-Side Enforced + Audited)
create or replace function public.banr_admin_status()
returns jsonb
language sql
stable
security definer
set search_path = ''
as $$
  select jsonb_build_object(
    'is_admin', banr_private.is_super_admin()
  );
$$;

create or replace function public.banr_admin_list_banners()
returns setof public.home_banners
language plpgsql
stable
security definer
set search_path = ''
as $$
begin
  perform banr_private.require_super_admin();
  return query
    select *
    from public.home_banners
    order by sort_order asc, updated_at desc;
end;
$$;

create or replace function public.banr_admin_upsert_banner(
  p_id uuid default null,
  p_title text default '',
  p_description text default '',
  p_image_url text default null,
  p_storage_path text default null,
  p_sponsored boolean default false,
  p_sort_order integer default 0,
  p_is_published boolean default false,
  p_starts_at timestamptz default null,
  p_ends_at timestamptz default null
)
returns public.home_banners
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_actor uuid := banr_private.require_super_admin();
  v_title text := trim(coalesce(p_title, ''));
  v_description text := trim(coalesce(p_description, ''));
  v_image_url text := nullif(trim(coalesce(p_image_url, '')), '');
  v_storage_path text := nullif(trim(coalesce(p_storage_path, '')), '');
  v_before public.home_banners%rowtype;
  v_after public.home_banners%rowtype;
begin
  if length(v_title) < 1 or length(v_title) > 120 then
    raise exception 'Banner title must be between 1 and 120 characters.';
  end if;
  if length(v_description) > 280 then
    raise exception 'Banner description must be 280 characters or fewer.';
  end if;
  if p_sort_order is null or p_sort_order < 0 then
    raise exception 'Sort order must be 0 or greater.';
  end if;
  if p_starts_at is not null and p_ends_at is not null and p_ends_at <= p_starts_at then
    raise exception 'Banner end time must be after start time.';
  end if;
  if v_image_url is not null and (
    v_image_url !~ '^https://[a-zA-Z0-9.-]+(:[0-9]+)?/.*$'
    or v_image_url ~* '^https://(localhost|127\.|0\.0\.0\.0|10\.|192\.168\.|172\.(1[6-9]|2[0-9]|3[0-1])\.|\[?::1\]?)'
  ) then
    raise exception 'Banner image URL must be a valid public HTTPS URL.';
  end if;
  if v_storage_path is not null and v_storage_path !~ '^banners/[0-9]{4}/[a-z0-9-]+\.(png|jpg|jpeg|webp)$' then
    raise exception 'Invalid banner storage path.';
  end if;

  if p_id is not null then
    select * into v_before from public.home_banners where id = p_id for update;
    if not found then
      raise exception 'Banner not found.';
    end if;

    update public.home_banners
    set title = v_title,
        description = v_description,
        image_url = v_image_url,
        storage_path = v_storage_path,
        sponsored = coalesce(p_sponsored, false),
        sort_order = p_sort_order,
        is_published = coalesce(p_is_published, false),
        starts_at = p_starts_at,
        ends_at = p_ends_at,
        updated_at = now(),
        updated_by = v_actor
    where id = p_id
    returning * into v_after;

    perform banr_private.write_admin_audit(
      v_actor, 'banner_update', 'public.home_banners', p_id::text,
      to_jsonb(v_before), to_jsonb(v_after)
    );
  else
    insert into public.home_banners (
      title, description, image_url, storage_path, sponsored,
      sort_order, is_published, starts_at, ends_at, updated_by
    )
    values (
      v_title, v_description, v_image_url, v_storage_path, coalesce(p_sponsored, false),
      p_sort_order, coalesce(p_is_published, false), p_starts_at, p_ends_at, v_actor
    )
    returning * into v_after;

    perform banr_private.write_admin_audit(
      v_actor, 'banner_create', 'public.home_banners', v_after.id::text,
      null, to_jsonb(v_after)
    );
  end if;

  return v_after;
end;
$$;

create or replace function public.banr_admin_reorder_banners(p_ordered_ids uuid[])
returns setof public.home_banners
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_actor uuid := banr_private.require_super_admin();
  v_idx integer;
  v_id uuid;
begin
  if p_ordered_ids is null or array_length(p_ordered_ids, 1) is null then
    raise exception 'Provide at least one banner ID to reorder.';
  end if;

  for v_idx in 1..array_length(p_ordered_ids, 1) loop
    v_id := p_ordered_ids[v_idx];
    update public.home_banners
    set sort_order = v_idx - 1,
        updated_at = now(),
        updated_by = v_actor
    where id = v_id;
  end loop;

  perform banr_private.write_admin_audit(
    v_actor, 'banner_reorder', 'public.home_banners', 'batch',
    null, jsonb_build_object('ordered_ids', to_jsonb(p_ordered_ids))
  );

  return query
    select *
    from public.home_banners
    order by sort_order asc, updated_at desc;
end;
$$;

create or replace function public.banr_admin_set_banner_published(
  p_id uuid,
  p_is_published boolean
)
returns public.home_banners
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_actor uuid := banr_private.require_super_admin();
  v_before public.home_banners%rowtype;
  v_after public.home_banners%rowtype;
begin
  select * into v_before from public.home_banners where id = p_id for update;
  if not found then
    raise exception 'Banner not found.';
  end if;

  update public.home_banners
  set is_published = coalesce(p_is_published, false),
      updated_at = now(),
      updated_by = v_actor
  where id = p_id
  returning * into v_after;

  perform banr_private.write_admin_audit(
    v_actor,
    case when v_after.is_published then 'banner_publish' else 'banner_unpublish' end,
    'public.home_banners',
    p_id::text,
    to_jsonb(v_before),
    to_jsonb(v_after)
  );

  return v_after;
end;
$$;

create or replace function public.banr_admin_delete_banner(p_id uuid)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_actor uuid := banr_private.require_super_admin();
  v_before public.home_banners%rowtype;
begin
  select * into v_before from public.home_banners where id = p_id for update;
  if not found then
    raise exception 'Banner not found.';
  end if;

  delete from public.home_banners where id = p_id;

  perform banr_private.write_admin_audit(
    v_actor, 'banner_delete', 'public.home_banners', p_id::text,
    to_jsonb(v_before), null
  );

  return jsonb_build_object(
    'deleted', true,
    'id', v_before.id,
    'storage_path', v_before.storage_path
  );
end;
$$;

-- 7. Least-Privilege Function Grants
revoke execute on all functions in schema banr_private from public, anon, authenticated;
grant execute on function banr_private.is_super_admin() to authenticated;

revoke execute on function
  public.banr_admin_status(),
  public.banr_admin_list_banners(),
  public.banr_admin_upsert_banner(uuid,text,text,text,text,boolean,integer,boolean,timestamptz,timestamptz),
  public.banr_admin_reorder_banners(uuid[]),
  public.banr_admin_set_banner_published(uuid,boolean),
  public.banr_admin_delete_banner(uuid)
from public, anon;

grant execute on function
  public.banr_admin_status(),
  public.banr_admin_list_banners(),
  public.banr_admin_upsert_banner(uuid,text,text,text,text,boolean,integer,boolean,timestamptz,timestamptz),
  public.banr_admin_reorder_banners(uuid[]),
  public.banr_admin_set_banner_published(uuid,boolean),
  public.banr_admin_delete_banner(uuid)
to authenticated;

commit;
