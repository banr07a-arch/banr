-- BANR Phase 1 & Phase 2 Integration Migration
-- Target: Compatible extension for BANR Patient Android App, Provider Portal Web, and Super Admin Web Portal.
-- Review carefully before applying to live Supabase. Do NOT execute automatically against production without confirming project ref match.

begin;

-- ============================================================
-- 0. Super Admin Authorization & Audit Logging (Zero-Trust)
-- ============================================================

create table if not exists banr_private.super_admins (
  user_id uuid primary key references auth.users(id) on delete cascade,
  role text not null default 'super_admin' check (role in ('super_admin')),
  created_at timestamptz not null default now()
);
alter table banr_private.super_admins enable row level security;
revoke all on banr_private.super_admins from public, anon, authenticated;

create table if not exists banr_private.admin_audit_logs (
  id uuid primary key default gen_random_uuid(),
  admin_user_id uuid not null references auth.users(id) on delete restrict,
  action text not null,
  target_type text not null,
  target_id text not null,
  before_data jsonb,
  after_data jsonb,
  reason text,
  created_at timestamptz not null default now()
);
create index if not exists admin_audit_logs_created_idx on banr_private.admin_audit_logs(created_at desc);
alter table banr_private.admin_audit_logs enable row level security;
revoke all on banr_private.admin_audit_logs from public, anon, authenticated;

create or replace function banr_private.is_super_admin(p_user uuid default auth.uid())
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select p_user is not null and exists (
    select 1 from banr_private.super_admins sa where sa.user_id = p_user
  );
$$;

create or replace function banr_private.require_super_admin()
returns uuid
language plpgsql
security definer
set search_path = ''
as $$
declare
  uid uuid := auth.uid();
begin
  if not banr_private.is_super_admin(uid) then
    raise exception 'Super Admin authorization required.';
  end if;
  return uid;
end;
$$;

create or replace function banr_private.write_admin_audit(
  p_admin_user_id uuid,
  p_action text,
  p_target_type text,
  p_target_id text,
  p_before jsonb default null,
  p_after jsonb default null,
  p_reason text default null
)
returns void
language sql
security definer
set search_path = ''
as $$
  insert into banr_private.admin_audit_logs(
    admin_user_id, action, target_type, target_id, before_data, after_data, reason
  )
  values (
    p_admin_user_id, p_action, p_target_type, p_target_id, p_before, p_after, nullif(btrim(p_reason), '')
  );
$$;

revoke execute on function banr_private.is_super_admin(uuid),
  banr_private.require_super_admin(),
  banr_private.write_admin_audit(uuid, text, text, text, jsonb, jsonb, text) from public, anon, authenticated;

-- ============================================================
-- 1. Phase 1: Dynamic Patient Home Banners & Editable App Content
-- ============================================================

create table if not exists public.home_banners (
  id uuid primary key default gen_random_uuid(),
  title text not null check (length(btrim(title)) between 1 and 120),
  description text not null default '',
  image_url text check (image_url is null or image_url ~* '^https://'),
  sponsored boolean not null default false,
  sort_order integer not null default 0,
  is_published boolean not null default false,
  starts_at timestamptz,
  ends_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  updated_by uuid references auth.users(id) on delete set null
);
create index if not exists home_banners_published_order_idx
  on public.home_banners(is_published, sort_order asc, updated_at desc);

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

-- Optional storage bucket for Super Admin banner artwork
insert into storage.buckets (id, name, public)
values ('banr-banners', 'banr-banners', true)
on conflict (id) do nothing;

drop policy if exists banr_banners_public_read on storage.objects;
create policy banr_banners_public_read
  on storage.objects
  for select
  to anon, authenticated
  using (bucket_id = 'banr-banners');

drop policy if exists banr_banners_admin_write on storage.objects;
create policy banr_banners_admin_write
  on storage.objects
  for all
  to authenticated
  using (bucket_id = 'banr-banners' and banr_private.is_super_admin(auth.uid()))
  with check (bucket_id = 'banr-banners' and banr_private.is_super_admin(auth.uid()));

create table if not exists public.app_content (
  key text primary key check (
    key in ('support_email', 'refund_terms', 'help_faqs', 'privacy_sections', 'expert_answers')
  ),
  payload jsonb not null default '{}'::jsonb,
  is_published boolean not null default false,
  updated_at timestamptz not null default now(),
  updated_by uuid references auth.users(id) on delete set null
);

alter table public.app_content enable row level security;
revoke all on public.app_content from public, anon, authenticated;
grant select on public.app_content to anon, authenticated;

drop policy if exists app_content_public_read on public.app_content;
create policy app_content_public_read
  on public.app_content
  for select
  to anon, authenticated
  using (is_published = true);

-- Super Admin Banner & Content RPCs (all audited, server-verified)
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
    select * from public.home_banners
    order by sort_order asc, updated_at desc;
end;
$$;

create or replace function public.banr_admin_upsert_banner(
  p_id uuid default null,
  p_title text default '',
  p_description text default '',
  p_image_url text default null,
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
  admin_uid uuid := banr_private.require_super_admin();
  clean_url text := nullif(btrim(p_image_url), '');
  before_row jsonb := null;
  saved_row public.home_banners%rowtype;
begin
  if clean_url is not null and clean_url !~* '^https://' then
    raise exception 'Banner image URL must use https://.';
  end if;

  if p_id is null then
    insert into public.home_banners(
      title, description, image_url, sponsored, sort_order, is_published, starts_at, ends_at, updated_by
    )
    values (
      btrim(p_title), coalesce(btrim(p_description), ''), clean_url, coalesce(p_sponsored, false),
      coalesce(p_sort_order, 0), coalesce(p_is_published, false), p_starts_at, p_ends_at, admin_uid
    )
    returning * into saved_row;

    perform banr_private.write_admin_audit(
      admin_uid, 'banner_create', 'home_banner', saved_row.id::text, null, to_jsonb(saved_row), null
    );
  else
    select to_jsonb(b) into before_row from public.home_banners b where b.id = p_id;
    if not found then
      raise exception 'Banner not found.';
    end if;

    update public.home_banners
      set title = btrim(p_title),
          description = coalesce(btrim(p_description), ''),
          image_url = clean_url,
          sponsored = coalesce(p_sponsored, false),
          sort_order = coalesce(p_sort_order, 0),
          is_published = coalesce(p_is_published, false),
          starts_at = p_starts_at,
          ends_at = p_ends_at,
          updated_at = now(),
          updated_by = admin_uid
    where id = p_id
    returning * into saved_row;

    perform banr_private.write_admin_audit(
      admin_uid, 'banner_update', 'home_banner', saved_row.id::text, before_row, to_jsonb(saved_row), null
    );
  end if;

  return saved_row;
end;
$$;

create or replace function public.banr_admin_reorder_banners(p_ids uuid[])
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  admin_uid uuid := banr_private.require_super_admin();
  idx integer;
begin
  if p_ids is null or array_length(p_ids, 1) is null then
    return;
  end if;
  for idx in 1 .. array_length(p_ids, 1) loop
    update public.home_banners
      set sort_order = idx - 1, updated_at = now(), updated_by = admin_uid
    where id = p_ids[idx];
  end loop;
  perform banr_private.write_admin_audit(
    admin_uid, 'banner_reorder', 'home_banner', 'order', null, jsonb_build_object('ids', p_ids), null
  );
end;
$$;

create or replace function public.banr_admin_delete_banner(p_id uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  admin_uid uuid := banr_private.require_super_admin();
  before_row jsonb;
begin
  select to_jsonb(b) into before_row from public.home_banners b where b.id = p_id;
  if not found then
    raise exception 'Banner not found.';
  end if;
  delete from public.home_banners where id = p_id;
  perform banr_private.write_admin_audit(
    admin_uid, 'banner_delete', 'home_banner', p_id::text, before_row, null, null
  );
end;
$$;

create or replace function public.banr_admin_list_app_content()
returns setof public.app_content
language plpgsql
stable
security definer
set search_path = ''
as $$
begin
  perform banr_private.require_super_admin();
  return query select * from public.app_content order by key;
end;
$$;

create or replace function public.banr_admin_upsert_app_content(
  p_key text,
  p_payload jsonb,
  p_is_published boolean default true
)
returns public.app_content
language plpgsql
security definer
set search_path = ''
as $$
declare
  admin_uid uuid := banr_private.require_super_admin();
  before_row jsonb;
  saved_row public.app_content%rowtype;
begin
  select to_jsonb(c) into before_row from public.app_content c where c.key = p_key;

  insert into public.app_content(key, payload, is_published, updated_at, updated_by)
  values (p_key, coalesce(p_payload, '{}'::jsonb), coalesce(p_is_published, true), now(), admin_uid)
  on conflict (key) do update
    set payload = excluded.payload,
        is_published = excluded.is_published,
        updated_at = now(),
        updated_by = admin_uid
  returning * into saved_row;

  perform banr_private.write_admin_audit(
    admin_uid, 'content_upsert', 'app_content', p_key, before_row, to_jsonb(saved_row), null
  );
  return saved_row;
end;
$$;

-- ============================================================
-- 2. Phase 2: Account Status, Support, Onboarding Approval & Shared Queues
-- ============================================================

-- 2A. Patient Account Status (patients cannot self-modify account_status)
alter table public.patient_profiles
  add column if not exists account_status text not null default 'active'
    check (account_status in ('active', 'restricted', 'suspended')),
  add column if not exists status_reason text,
  add column if not exists updated_at timestamptz not null default now();

revoke update on public.patient_profiles from authenticated;
grant update (name, age, sex) on public.patient_profiles to authenticated;

-- 2B. Patient Support Tickets (row-scoped to auth.uid(); no public leakage)
create table if not exists public.support_requests (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  category text not null default 'general' check (category in ('general', 'booking', 'token', 'account', 'refund')),
  subject text not null check (length(btrim(subject)) between 2 and 120),
  message text not null check (length(btrim(message)) between 4 and 1000),
  status text not null default 'open' check (status in ('open', 'in_progress', 'resolved', 'closed')),
  admin_response text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  responded_by uuid references auth.users(id) on delete set null
);
create index if not exists support_requests_user_idx on public.support_requests(user_id, created_at desc);

alter table public.support_requests enable row level security;
revoke all on public.support_requests from public, anon, authenticated;
grant select on public.support_requests to authenticated;
grant insert (category, subject, message) on public.support_requests to authenticated;

drop policy if exists support_requests_owner_read on public.support_requests;
create policy support_requests_owner_read
  on public.support_requests
  for select
  to authenticated
  using ((select auth.uid()) = user_id);

drop policy if exists support_requests_owner_insert on public.support_requests;
create policy support_requests_owner_insert
  on public.support_requests
  for insert
  to authenticated
  with check ((select auth.uid()) = user_id and status = 'open' and admin_response is null);

-- 2C. Facility Onboarding & Public Catalog Approval Gate
alter table public.facilities
  add column if not exists onboarding_status text not null default 'approved'
    check (onboarding_status in ('approved', 'pending', 'rejected', 'suspended')),
  add column if not exists reviewed_at timestamptz,
  add column if not exists review_note text;

drop policy if exists facilities_catalog on public.facilities;
create policy facilities_catalog
  on public.facilities
  for select
  to anon, authenticated
  using (onboarding_status = 'approved');

drop policy if exists doctors_catalog on public.doctors;
create policy doctors_catalog
  on public.doctors
  for select
  to anon, authenticated
  using (
    exists (
      select 1 from public.facilities f
      where f.id = doctors.facility_id and f.onboarding_status = 'approved'
    )
    or exists (
      select 1 from banr_private.provider_staff ps
      where ps.facility_id = doctors.facility_id and ps.user_id = (select auth.uid())
    )
  );

drop policy if exists opd_catalog on public.opd_sessions;
create policy opd_catalog
  on public.opd_sessions
  for select
  to anon, authenticated
  using (
    exists (
      select 1 from public.doctors d
      join public.facilities f on f.id = d.facility_id
      where d.id = opd_sessions.doctor_id
        and (
          f.onboarding_status = 'approved'
          or exists (
            select 1 from banr_private.provider_staff ps
            where ps.facility_id = f.id and ps.user_id = (select auth.uid())
          )
        )
    )
  );

create table if not exists public.provider_onboarding_requests (
  id uuid primary key default gen_random_uuid(),
  applicant_user_id uuid not null default auth.uid() references auth.users(id) on delete cascade,
  facility_id text not null check (facility_id ~ '^[a-z0-9-]+$'),
  facility_name text not null check (length(btrim(facility_name)) between 2 and 120),
  facility_type text not null check (facility_type in ('Clinic', 'Hospital')),
  area text not null check (length(btrim(area)) between 2 and 120),
  address text not null check (length(btrim(address)) between 4 and 240),
  hours text not null check (length(btrim(hours)) between 2 and 120),
  contact text,
  initial_doctor_name text not null check (length(btrim(initial_doctor_name)) between 2 and 120),
  initial_doctor_specialty text not null check (length(btrim(initial_doctor_specialty)) between 2 and 80),
  initial_doctor_fee integer not null default 500 check (initial_doctor_fee >= 0),
  status text not null default 'pending' check (status in ('pending', 'approved', 'rejected')),
  review_note text,
  created_at timestamptz not null default now(),
  reviewed_at timestamptz,
  reviewed_by uuid references auth.users(id) on delete set null
);
create index if not exists onboarding_applicant_idx
  on public.provider_onboarding_requests(applicant_user_id, created_at desc);

alter table public.provider_onboarding_requests enable row level security;
revoke all on public.provider_onboarding_requests from public, anon, authenticated;
grant select on public.provider_onboarding_requests to authenticated;

drop policy if exists onboarding_applicant_read on public.provider_onboarding_requests;
create policy onboarding_applicant_read
  on public.provider_onboarding_requests
  for select
  to authenticated
  using ((select auth.uid()) = applicant_user_id);

create or replace function public.banr_provider_submit_onboarding(p_data jsonb)
returns public.provider_onboarding_requests
language plpgsql
security definer
set search_path = ''
as $$
declare
  uid uuid := auth.uid();
  raw_name text := btrim(coalesce(p_data->>'facility_name', ''));
  slug text := nullif(btrim(p_data->>'facility_id'), '');
  fac_type text := coalesce(nullif(btrim(p_data->>'facility_type'), ''), 'Clinic');
  req_row public.provider_onboarding_requests%rowtype;
begin
  if uid is null then
    raise exception 'Sign in with a verified staff account first.';
  end if;

  if not exists (
    select 1 from auth.users u where u.id = uid and (u.email_confirmed_at is not null or u.phone_confirmed_at is not null)
  ) then
    raise exception 'Verify your account email before submitting onboarding.';
  end if;

  if slug is null then
    slug := regexp_replace(lower(raw_name), '[^a-z0-9]+', '-', 'g');
    slug := trim(both '-' from slug) || '-' || substr(replace(gen_random_uuid()::text, '-', ''), 1, 6);
  end if;

  if exists (select 1 from public.facilities f where f.id = slug) then
    raise exception 'A facility with this identifier already exists.';
  end if;

  insert into public.provider_onboarding_requests(
    applicant_user_id, facility_id, facility_name, facility_type,
    area, address, hours, contact,
    initial_doctor_name, initial_doctor_specialty, initial_doctor_fee, status
  )
  values (
    uid, slug, raw_name, fac_type,
    btrim(coalesce(p_data->>'area', '')),
    btrim(coalesce(p_data->>'address', '')),
    btrim(coalesce(p_data->>'hours', '9:00 AM - 8:00 PM')),
    nullif(btrim(p_data->>'contact'), ''),
    btrim(coalesce(p_data->>'initial_doctor_name', '')),
    btrim(coalesce(p_data->>'initial_doctor_specialty', 'General')),
    coalesce((p_data->>'initial_doctor_fee')::integer, 500),
    'pending'
  )
  returning * into req_row;

  return req_row;
end;
$$;

create or replace function public.banr_provider_my_onboarding()
returns setof public.provider_onboarding_requests
language sql
stable
security definer
set search_path = ''
as $$
  select * from public.provider_onboarding_requests
  where applicant_user_id = auth.uid()
  order by created_at desc;
$$;

-- 2D. Booking / Cancellation / Facility-Scoped Provider Queue Appointments
-- Allow rebooking after cancellation while preventing concurrent active bookings
alter table banr_private.appointments drop constraint if exists appointments_session_id_patient_id_key;
create unique index if not exists appointments_active_patient_uniq
  on banr_private.appointments(session_id, patient_id)
  where patient_id is not null and status in ('waiting', 'serving');

create or replace function banr_private.book_session(p_session uuid, p_name text, p_age integer, p_sex text)
returns uuid language plpgsql security definer set search_path = '' as $$
declare
  patient uuid := auth.uid();
  verified_phone text;
  acct_status text;
  fac_status text;
  session_row public.opd_sessions%rowtype;
  booking_id uuid;
  new_token integer;
begin
  select case when phone_confirmed_at is not null then '+' || ltrim(phone, '+') end
    into verified_phone
    from auth.users
    where id = patient and (email_confirmed_at is not null or phone_confirmed_at is not null);
  if not found then
    raise exception 'Verify your account before booking.';
  end if;

  select account_status into acct_status from public.patient_profiles where user_id = patient;
  if acct_status in ('suspended', 'restricted') then
    raise exception 'Your account is currently % and cannot place new bookings. Contact support.', acct_status;
  end if;

  select * into session_row from public.opd_sessions where id = p_session for update;
  if not found then raise exception 'Session unavailable.'; end if;

  select f.onboarding_status into fac_status
  from public.doctors d join public.facilities f on f.id = d.facility_id
  where d.id = session_row.doctor_id;
  if fac_status is distinct from 'approved' then
    raise exception 'This facility is not accepting bookings right now.';
  end if;

  select id into booking_id from banr_private.appointments
  where session_id = p_session
    and status in ('waiting', 'serving')
    and (patient_id = patient or (walkin_phone is not null and walkin_phone = verified_phone))
  order by token limit 1;
  if found then return booking_id; end if;

  if session_row.ends_at <= now() or session_row.status = 'closed'
    or session_row.booked_count >= session_row.capacity then
    raise exception 'Session unavailable or full. Choose another session.';
  end if;

  insert into public.patient_profiles(user_id, name, age, sex)
  values (patient, trim(p_name), p_age, p_sex)
  on conflict (user_id) do update set name = excluded.name, age = excluded.age, sex = excluded.sex, updated_at = now();

  update public.opd_sessions
    set last_token = last_token + 1, booked_count = booked_count + 1
    where id = p_session returning last_token into new_token;
  insert into banr_private.appointments(session_id, patient_id, token, source)
    values (p_session, patient, new_token, 'online') returning id into booking_id;
  return booking_id;
end;
$$;

create or replace function public.banr_patient_cancel_appointment(p_appointment uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  uid uuid := auth.uid();
  appt_row banr_private.appointments%rowtype;
  sess_status text;
begin
  if uid is null then
    raise exception 'Sign in required.';
  end if;

  select * into appt_row
  from banr_private.appointments a
  where a.id = p_appointment and a.patient_id = uid
  for update;
  if not found then
    raise exception 'Appointment not found.';
  end if;

  select s.status into sess_status
  from public.opd_sessions s
  where s.id = appt_row.session_id
  for update;

  if sess_status = 'closed' then
    raise exception 'Closed OPD appointments cannot be cancelled.';
  end if;
  if appt_row.status <> 'waiting' then
    raise exception 'Only waiting appointments can be cancelled.';
  end if;

  update banr_private.appointments set status = 'cancelled' where id = appt_row.id;
  update public.opd_sessions
    set booked_count = greatest(0, booked_count - 1)
    where id = appt_row.session_id;
end;
$$;

-- Provider queue appointment list strictly scoped to staff facility + selected doctor's session
-- Excludes passwords, OTPs, emails, and unrelated patients.
create or replace function public.banr_provider_session_appointments(p_session uuid)
returns table (
  id uuid,
  token integer,
  source text,
  status text,
  patient_name text,
  patient_age integer,
  patient_sex text
)
language plpgsql
stable
security definer
set search_path = ''
as $$
begin
  if not exists (
    select 1 from public.opd_sessions s
    join public.doctors d on d.id = s.doctor_id
    join banr_private.provider_staff ps on ps.facility_id = d.facility_id and ps.user_id = auth.uid()
    where s.id = p_session
  ) then
    raise exception 'Session access required.';
  end if;

  return query
    select
      a.id,
      a.token,
      a.source,
      a.status,
      coalesce(nullif(btrim(pp.name), ''), nullif(btrim(a.walkin_name), ''), 'Patient') as patient_name,
      coalesce(pp.age, a.walkin_age) as patient_age,
      coalesce(pp.sex, a.walkin_sex, '') as patient_sex
    from banr_private.appointments a
    left join public.patient_profiles pp on pp.user_id = a.patient_id
    where a.session_id = p_session
    order by a.token asc;
end;
$$;

-- ============================================================
-- 3. Super Admin Phase 2 RPCs (Audited, Server-Authorized, Least-Privilege)
-- ============================================================

create or replace function public.banr_admin_overview()
returns jsonb
language plpgsql
stable
security definer
set search_path = ''
as $$
begin
  perform banr_private.require_super_admin();
  return jsonb_build_object(
    'published_banners', (select count(*) from public.home_banners where is_published = true),
    'total_banners', (select count(*) from public.home_banners),
    'pending_onboarding', (select count(*) from public.provider_onboarding_requests where status = 'pending'),
    'approved_facilities', (select count(*) from public.facilities where onboarding_status = 'approved'),
    'open_support_requests', (select count(*) from public.support_requests where status in ('open', 'in_progress'))
  );
end;
$$;

create or replace function public.banr_admin_list_onboarding(p_status text default null)
returns setof public.provider_onboarding_requests
language plpgsql
stable
security definer
set search_path = ''
as $$
begin
  perform banr_private.require_super_admin();
  return query
    select * from public.provider_onboarding_requests
    where p_status is null or btrim(p_status) = '' or status = p_status
    order by case when status = 'pending' then 0 else 1 end, created_at desc;
end;
$$;

create or replace function public.banr_admin_review_onboarding(
  p_request_id uuid,
  p_decision text,
  p_note text default null
)
returns public.provider_onboarding_requests
language plpgsql
security definer
set search_path = ''
as $$
declare
  admin_uid uuid := banr_private.require_super_admin();
  req public.provider_onboarding_requests%rowtype;
  before_row jsonb;
begin
  if p_decision not in ('approved', 'rejected') then
    raise exception 'Decision must be approved or rejected.';
  end if;

  select * into req from public.provider_onboarding_requests where id = p_request_id for update;
  if not found then
    raise exception 'Onboarding request not found.';
  end if;
  before_row := to_jsonb(req);

  if p_decision = 'approved' then
    insert into public.facilities(
      id, name, type, area, address, hours, contact, onboarding_status, reviewed_at, review_note
    )
    values (
      req.facility_id, req.facility_name, req.facility_type, req.area, req.address,
      req.hours, req.contact, 'approved', now(), nullif(btrim(p_note), '')
    )
    on conflict (id) do update
      set onboarding_status = 'approved',
          reviewed_at = now(),
          review_note = nullif(btrim(p_note), '');

    if not exists (select 1 from public.doctors d where d.facility_id = req.facility_id) then
      insert into public.doctors(facility_id, name, specialty, fee, consultation_minutes)
      values (req.facility_id, req.initial_doctor_name, req.initial_doctor_specialty, req.initial_doctor_fee, 10);
    end if;

    insert into banr_private.provider_staff(user_id, facility_id)
    values (req.applicant_user_id, req.facility_id)
    on conflict (user_id, facility_id) do nothing;
  end if;

  update public.provider_onboarding_requests
    set status = p_decision,
        review_note = nullif(btrim(p_note), ''),
        reviewed_at = now(),
        reviewed_by = admin_uid
  where id = p_request_id
  returning * into req;

  perform banr_private.write_admin_audit(
    admin_uid, 'onboarding_' || p_decision, 'onboarding_request', req.id::text, before_row, to_jsonb(req), p_note
  );
  return req;
end;
$$;

create or replace function public.banr_admin_set_facility_status(
  p_facility_id text,
  p_status text,
  p_reason text default null
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  admin_uid uuid := banr_private.require_super_admin();
  prev_status text;
begin
  if p_status not in ('approved', 'pending', 'rejected', 'suspended') then
    raise exception 'Invalid facility status.';
  end if;
  select onboarding_status into prev_status from public.facilities where id = p_facility_id;
  if not found then
    raise exception 'Facility not found.';
  end if;

  update public.facilities
    set onboarding_status = p_status,
        reviewed_at = now(),
        review_note = nullif(btrim(p_reason), '')
  where id = p_facility_id;

  perform banr_private.write_admin_audit(
    admin_uid, 'facility_status', 'facility', p_facility_id,
    jsonb_build_object('onboarding_status', prev_status),
    jsonb_build_object('onboarding_status', p_status),
    p_reason
  );
end;
$$;

create or replace function public.banr_admin_list_patients()
returns table (
  user_id uuid,
  name text,
  age integer,
  sex text,
  account_status text,
  status_reason text,
  updated_at timestamptz
)
language plpgsql
stable
security definer
set search_path = ''
as $$
begin
  perform banr_private.require_super_admin();
  return query
    select p.user_id, p.name, p.age, p.sex, p.account_status, p.status_reason, p.updated_at
    from public.patient_profiles p
    order by p.updated_at desc;
end;
$$;

create or replace function public.banr_admin_set_patient_status(
  p_user_id uuid,
  p_status text,
  p_reason text default null
)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  admin_uid uuid := banr_private.require_super_admin();
  prev_status text;
begin
  if p_status not in ('active', 'restricted', 'suspended') then
    raise exception 'Invalid patient account status.';
  end if;
  select account_status into prev_status from public.patient_profiles where user_id = p_user_id;
  if not found then
    raise exception 'Patient profile not found.';
  end if;

  update public.patient_profiles
    set account_status = p_status,
        status_reason = nullif(btrim(p_reason), ''),
        updated_at = now()
  where user_id = p_user_id;

  perform banr_private.write_admin_audit(
    admin_uid, 'patient_status', 'patient_profile', p_user_id::text,
    jsonb_build_object('account_status', prev_status),
    jsonb_build_object('account_status', p_status),
    p_reason
  );
end;
$$;

create or replace function public.banr_admin_list_support_requests()
returns setof public.support_requests
language plpgsql
stable
security definer
set search_path = ''
as $$
begin
  perform banr_private.require_super_admin();
  return query
    select * from public.support_requests
    order by case when status in ('open', 'in_progress') then 0 else 1 end, created_at desc;
end;
$$;

create or replace function public.banr_admin_reply_support(
  p_request_id uuid,
  p_status text,
  p_response text
)
returns public.support_requests
language plpgsql
security definer
set search_path = ''
as $$
declare
  admin_uid uuid := banr_private.require_super_admin();
  before_row jsonb;
  saved_row public.support_requests%rowtype;
begin
  if p_status not in ('open', 'in_progress', 'resolved', 'closed') then
    raise exception 'Invalid support status.';
  end if;
  select to_jsonb(sr) into before_row from public.support_requests sr where sr.id = p_request_id;
  if not found then
    raise exception 'Support ticket not found.';
  end if;

  update public.support_requests
    set status = p_status,
        admin_response = nullif(btrim(p_response), ''),
        updated_at = now(),
        responded_by = admin_uid
  where id = p_request_id
  returning * into saved_row;

  perform banr_private.write_admin_audit(
    admin_uid, 'support_reply', 'support_request', p_request_id::text, before_row, to_jsonb(saved_row), null
  );
  return saved_row;
end;
$$;

create or replace function public.banr_admin_list_audit_logs(p_limit integer default 50)
returns setof banr_private.admin_audit_logs
language plpgsql
stable
security definer
set search_path = ''
as $$
begin
  perform banr_private.require_super_admin();
  return query
    select * from banr_private.admin_audit_logs
    order by created_at desc
    limit greatest(1, least(coalesce(p_limit, 50), 200));
end;
$$;

-- ============================================================
-- 4. Least-Privilege Function Grants
-- ============================================================

revoke execute on function
  public.banr_patient_cancel_appointment(uuid),
  public.banr_provider_submit_onboarding(jsonb),
  public.banr_provider_my_onboarding(),
  public.banr_provider_session_appointments(uuid),
  public.banr_admin_list_banners(),
  public.banr_admin_upsert_banner(uuid, text, text, text, boolean, integer, boolean, timestamptz, timestamptz),
  public.banr_admin_reorder_banners(uuid[]),
  public.banr_admin_delete_banner(uuid),
  public.banr_admin_list_app_content(),
  public.banr_admin_upsert_app_content(text, jsonb, boolean),
  public.banr_admin_overview(),
  public.banr_admin_list_onboarding(text),
  public.banr_admin_review_onboarding(uuid, text, text),
  public.banr_admin_set_facility_status(text, text, text),
  public.banr_admin_list_patients(),
  public.banr_admin_set_patient_status(uuid, text, text),
  public.banr_admin_list_support_requests(),
  public.banr_admin_reply_support(uuid, text, text),
  public.banr_admin_list_audit_logs(integer)
from public, anon;

grant execute on function
  public.banr_patient_cancel_appointment(uuid),
  public.banr_provider_submit_onboarding(jsonb),
  public.banr_provider_my_onboarding(),
  public.banr_provider_session_appointments(uuid),
  public.banr_admin_list_banners(),
  public.banr_admin_upsert_banner(uuid, text, text, text, boolean, integer, boolean, timestamptz, timestamptz),
  public.banr_admin_reorder_banners(uuid[]),
  public.banr_admin_delete_banner(uuid),
  public.banr_admin_list_app_content(),
  public.banr_admin_upsert_app_content(text, jsonb, boolean),
  public.banr_admin_overview(),
  public.banr_admin_list_onboarding(text),
  public.banr_admin_review_onboarding(uuid, text, text),
  public.banr_admin_set_facility_status(text, text, text),
  public.banr_admin_list_patients(),
  public.banr_admin_set_patient_status(uuid, text, text),
  public.banr_admin_list_support_requests(),
  public.banr_admin_reply_support(uuid, text, text),
  public.banr_admin_list_audit_logs(integer)
to authenticated;

commit;
