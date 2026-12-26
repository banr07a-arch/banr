-- BANR Admin operations compatibility. Existing content views and admin login are preserved.
-- Uses the live booking/provider/onboarding function signatures with narrow added gates.
begin;
alter table public.facilities
  add column if not exists is_suspended boolean not null default false,
  add column if not exists suspension_reason text,
  add column if not exists suspended_at timestamptz;
create policy banr_facility_no_suspended_catalog on public.facilities
  as restrictive for select to anon, authenticated using (not is_suspended);
alter table public.patient_profiles
  add column if not exists account_status text not null default 'active' check (account_status in ('active','suspended','blocked')),
  add column if not exists status_reason text,
  add column if not exists status_updated_at timestamptz;
-- Preserve every original client-writable field, but deny direct new status writes.
revoke insert, update on public.patient_profiles from authenticated;
grant insert (user_id,name,age,sex,mobile), update (user_id,name,age,sex,mobile) on public.patient_profiles to authenticated;
create table banr_private.facility_subscriptions (
  facility_id text primary key references public.facilities(id) on delete cascade,
  plan_id uuid references banr_private.onboarding_plans(id) on delete set null,
  status text not null default 'trial' check (status in ('trial','active','past_due','cancelled')),
  billing_reference text, current_period_end timestamptz, notes text, updated_at timestamptz not null default now()
);
alter table banr_private.facility_subscriptions enable row level security;
revoke all on banr_private.facility_subscriptions from public, anon, authenticated;
create table banr_private.platform_settings (
  singleton boolean primary key default true check (singleton), value jsonb not null check (jsonb_typeof(value)='object')
);
alter table banr_private.platform_settings enable row level security;
revoke all on banr_private.platform_settings from public, anon, authenticated;

CREATE OR REPLACE FUNCTION banr_private.book_session(p_session uuid, p_name text, p_age integer, p_sex text)
 RETURNS uuid
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  patient uuid := auth.uid();
  verified_phone text;
  session_row public.opd_sessions%rowtype;
  booking_id uuid;
  new_token integer;
begin
  select case when phone_confirmed_at is not null then '+' || ltrim(phone, '+') end into verified_phone from auth.users where id = patient and (email_confirmed_at is not null or phone_confirmed_at is not null);
  if not found then raise exception 'Verify your account before booking.';
  end if;

  if exists(select 1 from public.patient_profiles where user_id=patient and account_status<>'active') then
    raise exception 'Your patient account is suspended. Contact BANR support.';
  end if;
  if exists(select 1 from banr_private.platform_settings where singleton and value->'pause_new_bookings'='true'::jsonb) then
    raise exception 'New bookings are temporarily paused.';
  end if;
  select * into session_row from public.opd_sessions where id = p_session for update;
  if not found then raise exception 'Session unavailable.'; end if;

  if not exists(select 1 from public.doctors d join public.facilities f on f.id=d.facility_id
    where d.id=session_row.doctor_id and f.booking_enabled and f.accepts_online
      and d.available_for_booking and not f.is_demo and not f.is_suspended and f.merged_into is null
      and session_row.starts_at < now()+make_interval(days=>f.advance_booking_days+1)
      and (session_row.starts_at at time zone 'Asia/Kolkata')::date <= (now() at time zone 'Asia/Kolkata')::date+f.advance_booking_days
      for share of f) then
    raise exception 'This facility is not accepting online appointments for this session.';
  end if;

  select id into booking_id from banr_private.appointments
  where session_id = p_session and (patient_id = patient or walkin_phone = verified_phone)
  order by token limit 1;
  if found then
    if exists(select 1 from banr_private.appointments where id=booking_id and status='cancelled') then
      raise exception 'This appointment was cancelled. Choose another session.';
    end if;
    return booking_id;
  end if;

  if session_row.ends_at <= now() or session_row.status = 'closed'
    or session_row.booked_count >= session_row.capacity then
    raise exception 'Session unavailable or full. Choose another session.';
  end if;

  insert into public.patient_profiles(user_id, name, age, sex)
  values (patient, trim(p_name), p_age, p_sex)
  on conflict (user_id) do update set name = excluded.name, age = excluded.age, sex = excluded.sex;

  update public.opd_sessions
    set last_token = last_token + 1, booked_count = booked_count + 1
    where id = p_session returning last_token into new_token;
  insert into banr_private.appointments(session_id, patient_id, token, source)
    values (p_session, patient, new_token, 'online') returning id into booking_id;
  return booking_id;
end;
$function$;
CREATE OR REPLACE FUNCTION public.banr_provider_action(p_session uuid, p_action text, p_expected_token integer, p_data jsonb DEFAULT '{}'::jsonb)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  s public.opd_sessions%rowtype;
  next_id uuid;
  next_token integer;
  phone_arg text;
  name_arg text;
  age_arg integer;
  sex_arg text;
  revised timestamptz;
  delay_minutes integer;
  ahead integer;
  pending integer;
  wait_minutes integer;
  walkin_result jsonb;
begin
  select ops.* into s from public.opd_sessions ops join public.doctors d on d.id=ops.doctor_id
  join banr_private.provider_staff staff on staff.facility_id=d.facility_id and staff.user_id=auth.uid()
  where ops.id=p_session for update of ops;
  if not found then raise exception 'Session access required.'; end if;
  if s.status='closed' then raise exception 'OPD already closed.'; end if;
  if p_action in ('start','next','no_show','pause','resume','close','late')
    and s.current_token is distinct from p_expected_token then
    raise exception 'Queue changed. Refresh and try again.';
  end if;

  if p_action in ('start','walkin','late') and not exists(
    select 1 from public.doctors d join public.facilities f on f.id=d.facility_id
    where d.id=s.doctor_id and f.booking_enabled and not f.is_demo and not f.is_suspended and f.merged_into is null for share of f
  ) then raise exception 'Activate appointment service first.'; end if;
  case p_action
  when 'walkin' then
    if exists(select 1 from banr_private.platform_settings where singleton and value->'pause_new_bookings'='true'::jsonb) then raise exception 'New bookings are temporarily paused.'; end if;
    if s.ends_at<=now() then raise exception 'This session has ended.'; end if;
    phone_arg := regexp_replace(coalesce(p_data->>'mobile',''),'[[:space:]-]','','g');
    if phone_arg ~ '^[0-9]{10}$' then phone_arg := '+91'||phone_arg; end if;
    name_arg := nullif(btrim(p_data->>'name'),'');
    age_arg := (p_data->>'age')::integer;
    sex_arg := p_data->>'sex';
    if phone_arg !~ '^\+[1-9][0-9]{7,14}$' or name_arg is null or length(name_arg)>80
      or age_arg is null or age_arg not between 0 and 120
      or sex_arg is null or sex_arg not in ('Female','Male','Intersex','Prefer not to say') then
      raise exception 'Enter a valid name, mobile number, age and sex.';
    end if;
    select a.token into next_token from banr_private.appointments a
      where a.session_id=s.id and a.walkin_phone=phone_arg and a.status in ('waiting','serving')
      order by a.token limit 1;
    if not found then
      if s.booked_count>=s.capacity then raise exception 'Appointment limit reached.'; end if;
      update public.opd_sessions set last_token=last_token+1,booked_count=booked_count+1
      where id=s.id returning last_token into next_token;
      insert into banr_private.appointments(session_id,token,source,walkin_phone,walkin_name,walkin_age,walkin_sex)
      values(s.id,next_token,'walkin',phone_arg,name_arg,age_arg,sex_arg);
    end if;
    select count(*) into ahead from banr_private.appointments
      where session_id=s.id and token<next_token and status='waiting';
    wait_minutes := case
      when next_token=s.current_token and s.status='open' then 0
      when s.status='paused' or (s.status='late' and s.revised_start_at is null) then null
      when s.status in ('scheduled','late') then ahead*s.consultation_minutes+
        ceil(greatest(0,extract(epoch from (coalesce(s.revised_start_at,s.starts_at)-now())))/60)::integer
      else ahead*s.consultation_minutes+case when s.current_started_at is null then 0 else
        ceil(greatest(0,s.consultation_minutes-extract(epoch from (now()-s.current_started_at))/60))::integer end end;
    walkin_result := jsonb_build_object('token',next_token,'waiting_ahead',ahead,'wait_minutes',wait_minutes);
  when 'late' then
    delay_minutes := (p_data->>'delay_minutes')::integer;
    if delay_minutes is not null and delay_minutes not in (5,10,15,20,25,30) then
      raise exception 'Choose a delay of 5 to 30 minutes.';
    end if;
    revised := coalesce(clock_timestamp() + make_interval(mins => delay_minutes),
      (p_data->>'revised_start_at')::timestamptz);
    if s.status not in ('scheduled','late') or revised is null or revised<=now() or revised>=s.ends_at then
      raise exception 'Choose a future start time before the session ends.';
    end if;
    update public.opd_sessions set status='late',revised_start_at=revised where id=s.id;
  when 'pause' then
    if s.status<>'open' then raise exception 'Start OPD before pausing.'; end if;
    update public.opd_sessions set status='paused' where id=s.id;
  when 'resume' then
    if s.status<>'paused' then raise exception 'This OPD is not paused.'; end if;
    update public.opd_sessions set status='open' where id=s.id;
  when 'close' then
    select count(*) into pending from banr_private.appointments
      where session_id=s.id and status in ('waiting','serving');
    if pending is distinct from (p_data->>'pending_count')::integer then
      raise exception 'Pending patient count changed. Refresh before closing OPD.';
    end if;
    update banr_private.appointments set status='cancelled'
      where session_id=s.id and status in ('waiting','serving');
    update public.opd_sessions set status='closed',current_started_at=null where id=s.id;
  when 'start','next','no_show' then
    if p_action='start' and (s.status not in ('scheduled','late') or s.ends_at<=now()) then
      raise exception 'This OPD cannot be started.';
    elsif p_action<>'start' and s.status<>'open' then
      raise exception 'Start or resume OPD first.';
    end if;
    if p_action in ('next','no_show') and s.current_started_at + interval '10 seconds' > clock_timestamp() then
      raise exception 'Wait 10 seconds after the current token was called.';
    end if;
    if p_action='no_show' and not exists(select 1 from banr_private.appointments
      where session_id=s.id and token=s.current_token and status='serving') then
      raise exception 'No current patient to mark absent.';
    end if;
    if p_action<>'start' then
      update banr_private.appointments set status=case when p_action='no_show' then 'no_show' else 'completed' end
      where session_id=s.id and token=s.current_token and status='serving';
    end if;
    select id,token into next_id,next_token from banr_private.appointments
      where session_id=s.id and status='waiting' order by token limit 1;
    if found then
      update banr_private.appointments set status='serving' where id=next_id;
    end if;
    update public.opd_sessions set status='open',current_token=coalesce(next_token,s.current_token),
      current_started_at=case when next_token is null then null else clock_timestamp() end,
      revised_start_at=null where id=s.id;
  else raise exception 'Unknown queue action.';
  end case;
  return public.banr_provider_queue(s.id)||jsonb_build_object('walkin',walkin_result);
end;
$function$;
CREATE OR REPLACE FUNCTION public.banr_onboarding_submit(p_data jsonb, p_client text)
 RETURNS uuid
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
 f text:=trim(p_data->>'facility'); c text:=trim(p_data->>'contact');
 e text:=lower(trim(p_data->>'email')); p text:=regexp_replace(p_data->>'phone','[ .()-]','','g');
 m text:=p_data->>'mode'; rid uuid; tries integer; claim text:=nullif(trim(p_data->>'claim_id'),''); initial jsonb; external_id text:=nullif(p_data->>'external_id','');
begin
 if exists(select 1 from banr_private.platform_settings where singleton and value->'pause_provider_onboarding'='true'::jsonb) then raise exception 'Provider onboarding is temporarily paused.'; end if;
 if p ~ '^[0-9]{10}$' then p:='+91'||p; end if;
 if f is null or length(f) not between 2 and 120 or c is null or length(c) not between 2 and 100
   or e is null or length(e)>254 or e !~ '^[^[:space:]@]+@[^[:space:]@]+[.][^[:space:]@]+$'
   or p is null or p !~ '^[+][1-9][0-9]{10,14}$' or m is null or m not in ('self','assisted') then
   raise exception 'Check the facility name and contact details.';
 end if;
 insert into banr_private.onboarding_rate(key,period,attempts) values(p_client,now(),1)
 on conflict(key) do update set
   attempts=case when onboarding_rate.period < now()-interval '1 hour' then 1 else onboarding_rate.attempts+1 end,
   period=case when onboarding_rate.period < now()-interval '1 hour' then now() else onboarding_rate.period end
 returning attempts into tries;
 if tries>5 then return null; end if;
 if external_id is not null then
   if external_id !~ '^osm:(node|way|relation)/[1-9][0-9]{0,17}$' then raise exception 'Invalid external listing.'; end if;
   if claim is null then select coalesce(merged_into,id) into claim from public.facilities where external_place_id=external_id; end if;
 end if;
 if claim is not null then
   select name into f from public.facilities where id=claim and not is_demo and not booking_enabled and merged_into is null;
   if not found then raise exception 'Select an available facility from the directory.'; end if;
 end if;
 initial:=jsonb_strip_nulls(jsonb_build_object('type',case when p_data->>'type' in ('Clinic','Hospital') then p_data->>'type' end,
   'address',left(p_data->>'address',500),'area',left(p_data->>'area',120),'requestedDoctors',left(p_data->>'doctor_count',4)));
 begin
 insert into banr_private.onboarding_requests(facility_name,contact_name,phone,email,mode,history,claim_facility_id,profile,claim_external_id)
 values(f,c,p,e,m,jsonb_build_array(jsonb_build_object('status','Requested','at',now())),claim,initial,external_id) returning id into rid;
 exception when unique_violation then return '00000000-0000-0000-0000-000000000001'::uuid;
 end;
 insert into banr_private.onboarding_outbox(request_id,template,channel) values(rid,'team','team');
 if m='self' then perform banr_private.onboarding_link(rid); end if;
 return rid;
end;
$function$;
create or replace function public.banr_admin_ops(p_token text, p_action text, p_data jsonb default '{}'::jsonb)
returns jsonb
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_actor text;
  v_limit integer := least(200, greatest(10, coalesce((p_data->>'limit')::integer, 50)));
  v_offset integer := least(100000, greatest(0, coalesce((p_data->>'offset')::integer, 0)));
  v_search text := nullif(lower(trim(coalesce(p_data->>'search', ''))), '');
  v_facility text := nullif(trim(coalesce(p_data->>'facility_id', '')), '');
  v_status text := nullif(trim(coalesce(p_data->>'status', '')), '');
  v_id uuid;
  v_sess uuid;
  v_reason text;
  v_booked integer;
begin
  if p_token is null or p_token !~ '^[a-f0-9]{64}$' then
    raise exception 'Super Admin sign-in required.' using errcode = '42501';
  end if;
  select username into v_actor
  from banr_private.admin_sessions
  where token_hash = extensions.digest(p_token, 'sha256') and expires_at > now();
  if not found then
    raise exception 'Super Admin sign-in required.' using errcode = '42501';
  end if;

  -- Email-issued bearer sessions cease to work when owner membership is revoked.
  if v_actor like 'email\_%' escape '\' and not exists (
    select 1 from banr_private.super_admins sa join auth.users u on u.id=sa.user_id
    where v_actor='email_'||substr(replace(sa.user_id::text,'-',''),1,24)
      and u.email_confirmed_at is not null and (u.banned_until is null or u.banned_until<=now())
  ) then raise exception 'Super Admin sign-in required.' using errcode='42501'; end if;
  case p_action
  when 'analytics' then
    return jsonb_build_object(
      'facilities', jsonb_build_object(
        'total', (select count(*) from public.facilities where not is_demo and merged_into is null),
        'active_booking', (select count(*) from public.facilities where not is_demo and merged_into is null and booking_enabled and not is_suspended),
        'suspended', (select count(*) from public.facilities where not is_demo and merged_into is null and is_suspended),
        'directory_only', (select count(*) from public.facilities where not is_demo and merged_into is null and directory_only and not is_suspended)
      ),
      'onboarding', jsonb_build_object(
        'total', (select count(*) from banr_private.onboarding_requests),
        'pending_approval', (select count(*) from banr_private.onboarding_requests where status = 'Pending Approval'),
        'stuck_48h', (select count(*) from banr_private.onboarding_requests where changed_at < now() - interval '48 hours' and status not in ('Approved', 'Rejected')),
        'approved', (select count(*) from banr_private.onboarding_requests where status = 'Approved'),
        'rejected', (select count(*) from banr_private.onboarding_requests where status = 'Rejected')
      ),
      'doctors', jsonb_build_object(
        'total', (select count(*) from public.doctors d join public.facilities f on f.id = d.facility_id where not f.is_demo and f.merged_into is null),
        'bookable', (select count(*) from public.doctors d join public.facilities f on f.id = d.facility_id where not f.is_demo and f.merged_into is null and d.available_for_booking)
      ),
      'patients', jsonb_build_object(
        'total', (select count(*) from public.patient_profiles),
        'active', (select count(*) from public.patient_profiles where account_status = 'active'),
        'suspended', (select count(*) from public.patient_profiles where account_status <> 'active')
      ),
      'today_appointments', jsonb_build_object(
        'total', (select count(*) from banr_private.appointments a join public.opd_sessions s on s.id = a.session_id where (s.starts_at at time zone 'Asia/Kolkata')::date = (now() at time zone 'Asia/Kolkata')::date),
        'online', (select count(*) from banr_private.appointments a join public.opd_sessions s on s.id = a.session_id where (s.starts_at at time zone 'Asia/Kolkata')::date = (now() at time zone 'Asia/Kolkata')::date and a.source = 'online'),
        'walkin', (select count(*) from banr_private.appointments a join public.opd_sessions s on s.id = a.session_id where (s.starts_at at time zone 'Asia/Kolkata')::date = (now() at time zone 'Asia/Kolkata')::date and a.source = 'walkin'),
        'waiting_or_serving', (select count(*) from banr_private.appointments a join public.opd_sessions s on s.id = a.session_id where (s.starts_at at time zone 'Asia/Kolkata')::date = (now() at time zone 'Asia/Kolkata')::date and a.status in ('waiting', 'serving')),
        'completed', (select count(*) from banr_private.appointments a join public.opd_sessions s on s.id = a.session_id where (s.starts_at at time zone 'Asia/Kolkata')::date = (now() at time zone 'Asia/Kolkata')::date and a.status = 'completed')
      ),
      'live_opd', jsonb_build_object(
        'open', (select count(*) from public.opd_sessions where status = 'open' and ends_at > now()),
        'paused', (select count(*) from public.opd_sessions where status = 'paused' and ends_at > now()),
        'late', (select count(*) from public.opd_sessions where status = 'late' and ends_at > now()),
        'scheduled_today', (select count(*) from public.opd_sessions where status = 'scheduled' and (starts_at at time zone 'Asia/Kolkata')::date = (now() at time zone 'Asia/Kolkata')::date)
      ),
      'support', jsonb_build_object(
        'open', (select count(*) from banr_private.support_tickets where status = 'Open'),
        'in_progress', (select count(*) from banr_private.support_tickets where status = 'In Progress'),
        'resolved', (select count(*) from banr_private.support_tickets where status = 'Resolved')
      )
    );

  when 'directory_page' then
    return jsonb_build_object(
      'items', (
        select coalesce(jsonb_agg(to_jsonb(f) order by f.name), '[]'::jsonb)
        from (
          select id, name, type, area, address, hours, contact, website, photo_url,
                 latitude, longitude, booking_enabled, accepts_online, directory_only,
                 is_suspended, suspension_reason, suspended_at,
                 exists(select 1 from banr_private.provider_staff s where s.facility_id = fac.id) as assigned
          from public.facilities fac
          where not is_demo
            and merged_into is null
            and (nullif(p_data->>'type', '') is null or type = p_data->>'type')
            and (
              v_status is null
              or (v_status = 'active' and booking_enabled and not is_suspended)
              or (v_status = 'suspended' and is_suspended)
              or (v_status = 'directory' and not booking_enabled and not is_suspended)
            )
            and (v_search is null or strpos(lower(concat_ws(' ', name, area, address, id)), v_search) > 0)
          order by name
          limit v_limit offset v_offset
        ) f
      )
    );

  when 'facility_suspend', 'facility_unsuspend' then
    if v_facility is null then raise exception 'Facility ID required.'; end if;
    perform 1 from public.facilities where id = v_facility and not is_demo and merged_into is null for update;
    if not found then raise exception 'Facility not found.'; end if;
    if p_action = 'facility_suspend' then
      v_reason := nullif(trim(coalesce(p_data->>'reason', '')), '');
      if v_reason is null or length(v_reason) < 3 then
        raise exception 'Enter a suspension reason (at least 3 characters).';
      end if;
      update public.facilities
      set is_suspended = true,
          suspension_reason = left(v_reason, 500),
          suspended_at = now(),
          booking_enabled = false,
          directory_only = true
      where id = v_facility;
    else
      update public.facilities
      set is_suspended = false,
          suspension_reason = null,
          suspended_at = null
      where id = v_facility;
    end if;
    insert into banr_private.directory_audit (action, subject) values (p_action, v_facility);
    insert into banr_private.admin_activity_logs (actor_username, module, action, target_id, details)
    values (v_actor, 'directory', p_action, v_facility, jsonb_build_object('reason_recorded', v_reason is not null));
    return jsonb_build_object('ok', true);

  when 'doctors_list' then
    return jsonb_build_object(
      'facilities', (
        select coalesce(jsonb_agg(jsonb_build_object('id', id, 'name', name, 'type', type) order by name), '[]'::jsonb)
        from public.facilities where not is_demo and merged_into is null
      ),
      'items', (
        select coalesce(jsonb_agg(to_jsonb(row) order by row.facility_name, row.name), '[]'::jsonb)
        from (
          select d.id, d.facility_id, f.name as facility_name, f.type as facility_type,
                 d.name, d.specialty, d.fee, d.consultation_minutes, d.available_for_booking,
                 (select count(*)::integer from public.opd_sessions s where s.doctor_id = d.id and s.ends_at > now()) as upcoming_sessions
          from public.doctors d
          join public.facilities f on f.id = d.facility_id
          where not f.is_demo
            and f.merged_into is null
            and (v_facility is null or d.facility_id = v_facility)
            and (v_status is null or (v_status = 'available' and d.available_for_booking) or (v_status = 'paused' and not d.available_for_booking))
            and (v_search is null or strpos(lower(concat_ws(' ', d.name, d.specialty, f.name)), v_search) > 0)
          order by f.name, d.name
          limit v_limit offset v_offset
        ) row
      )
    );

  when 'doctor_save' then
    if v_facility is null or not exists(select 1 from public.facilities where id = v_facility and not is_demo and merged_into is null) then
      raise exception 'Choose a valid facility.';
    end if;
    if nullif(trim(coalesce(p_data->>'name', '')), '') is null
       or nullif(trim(coalesce(p_data->>'specialty', '')), '') is null
       or coalesce((p_data->>'fee')::integer, -1) < 0
       or coalesce((p_data->>'consultation_minutes')::integer, 0) not between 1 and 180 then
      raise exception 'Enter a valid doctor name, specialty, fee (>= 0), and consultation minutes (1-180).';
    end if;
    v_id := nullif(p_data->>'id', '')::uuid;
    if v_id is null then
      insert into public.doctors (facility_id, name, specialty, fee, consultation_minutes, available_for_booking)
      values (
        v_facility,
        left(trim(p_data->>'name'), 120),
        left(trim(p_data->>'specialty'), 120),
        (p_data->>'fee')::integer,
        (p_data->>'consultation_minutes')::integer,
        coalesce((p_data->>'available_for_booking')::boolean, true)
      )
      returning id into v_id;
    else
      update public.doctors
      set name = left(trim(p_data->>'name'), 120),
          specialty = left(trim(p_data->>'specialty'), 120),
          fee = (p_data->>'fee')::integer,
          consultation_minutes = (p_data->>'consultation_minutes')::integer,
          available_for_booking = coalesce((p_data->>'available_for_booking')::boolean, available_for_booking)
      where id = v_id and facility_id = v_facility;
      if not found then raise exception 'Doctor not found for this facility.'; end if;
    end if;
    insert into banr_private.admin_activity_logs (actor_username, module, action, target_id, details)
    values (v_actor, 'doctors', 'doctor_save', v_id::text, jsonb_build_object('facility_id', v_facility, 'name', trim(p_data->>'name')));
    return jsonb_build_object('id', v_id);

  when 'doctor_delete' then
    v_id := (p_data->>'id')::uuid;
    begin
      delete from public.doctors where id = v_id;
      if not found then raise exception 'Doctor not found.'; end if;
    exception when foreign_key_violation then
      raise exception 'Doctors with OPD sessions cannot be deleted. Pause booking availability instead.';
    end;
    insert into banr_private.admin_activity_logs (actor_username, module, action, target_id)
    values (v_actor, 'doctors', 'doctor_delete', v_id::text);
    return jsonb_build_object('ok', true);

  when 'patients_list' then
    return jsonb_build_object(
      'items', (
        select coalesce(jsonb_agg(to_jsonb(row) order by row.name), '[]'::jsonb)
        from (
          select p.user_id, p.name, p.age, p.sex, p.mobile, p.account_status, p.status_reason, p.status_updated_at,
                 u.email, (u.email_confirmed_at is not null) as email_verified, u.created_at,
                 (select count(*)::integer from banr_private.appointments a where a.patient_id = p.user_id) as total_bookings,
                 (select count(*)::integer from banr_private.appointments a where a.patient_id = p.user_id and a.status in ('waiting', 'serving')) as active_bookings
          from public.patient_profiles p
          left join auth.users u on u.id = p.user_id
          where (v_status is null or p.account_status = v_status)
            and (v_search is null or strpos(lower(concat_ws(' ', p.name, u.email, p.mobile)), v_search) > 0)
          order by p.name
          limit v_limit offset v_offset
        ) row
      )
    );

  when 'patient_status' then
    v_id := (p_data->>'user_id')::uuid;
    if coalesce(p_data->>'account_status', '') not in ('active', 'suspended', 'blocked') then
      raise exception 'Choose active, suspended, or blocked.';
    end if;
    v_reason := nullif(trim(coalesce(p_data->>'reason', '')), '');
    if p_data->>'account_status' <> 'active' and v_reason is null then
      raise exception 'Enter a reason when suspending or blocking a patient.';
    end if;
    update public.patient_profiles
    set account_status = p_data->>'account_status',
        status_reason = case when p_data->>'account_status' = 'active' then null else left(v_reason, 300) end,
        status_updated_at = now()
    where user_id = v_id;
    if not found then raise exception 'Patient profile not found.'; end if;
    insert into banr_private.admin_activity_logs (actor_username, module, action, target_id, details)
    values (v_actor, 'patients', 'patient_status_' || (p_data->>'account_status'), v_id::text, jsonb_build_object('reason_recorded', v_reason is not null));
    return jsonb_build_object('ok', true);

  when 'appointments_list' then
    return jsonb_build_object(
      'facilities', (
        select coalesce(jsonb_agg(jsonb_build_object('id', id, 'name', name) order by name), '[]'::jsonb)
        from public.facilities where not is_demo and merged_into is null
      ),
      'items', (
        select coalesce(jsonb_agg(to_jsonb(row) order by row.starts_at desc, row.token), '[]'::jsonb)
        from (
          select a.id, a.session_id, a.token, a.source, a.status,
                 coalesce(pp.name, a.walkin_name, 'Patient') as patient_name,
                 coalesce(pp.age, a.walkin_age) as age,
                 coalesce(pp.sex, a.walkin_sex) as sex,
                 coalesce(a.walkin_phone, pp.mobile, u.email) as contact,
                 f.id as facility_id, f.name as facility_name,
                 d.id as doctor_id, d.name as doctor_name,
                 s.name as session_name, s.starts_at, s.ends_at, s.status as opd_status
          from banr_private.appointments a
          join public.opd_sessions s on s.id = a.session_id
          join public.doctors d on d.id = s.doctor_id
          join public.facilities f on f.id = d.facility_id
          left join public.patient_profiles pp on pp.user_id = a.patient_id
          left join auth.users u on u.id = a.patient_id
          where not f.is_demo
            and (v_facility is null or f.id = v_facility)
            and (v_status is null or a.status = v_status)
            and (nullif(p_data->>'source', '') is null or a.source = p_data->>'source')
            and (nullif(p_data->>'day', '') is null or (s.starts_at at time zone 'Asia/Kolkata')::date = (p_data->>'day')::date)
            and (v_search is null or strpos(lower(concat_ws(' ', pp.name, a.walkin_name, a.walkin_phone, u.email, d.name, f.name, '#' || a.token)), v_search) > 0)
          order by s.starts_at desc, a.token
          limit v_limit offset v_offset
        ) row
      )
    );

  when 'appointment_cancel' then
    v_id := (p_data->>'id')::uuid;
    select session_id into v_sess
    from banr_private.appointments where id = v_id and status = 'waiting';
    if not found then
      raise exception 'Only waiting appointments can be cancelled here.';
    end if;
    perform 1 from public.opd_sessions where id = v_sess for update;
    update banr_private.appointments set status = 'cancelled' where id = v_id and status = 'waiting' and session_id=v_sess;
    if not found then raise exception 'Only waiting appointments can be cancelled here.'; end if;
    update public.opd_sessions set booked_count = greatest(0, booked_count - 1) where id = v_sess returning booked_count into v_booked;
    insert into banr_private.admin_activity_logs (actor_username, module, action, target_id, details)
    values (v_actor, 'appointments', 'appointment_cancel', v_id::text, jsonb_build_object('reason', nullif(trim(coalesce(p_data->>'reason', '')), '')));
    return jsonb_build_object('ok', true, 'booked_count', v_booked);

  when 'opd_monitor' then
    return jsonb_build_object(
      'items', (
        select coalesce(jsonb_agg(to_jsonb(row) order by row.starts_at asc), '[]'::jsonb)
        from (
          select s.id, s.name as session_name, s.starts_at, s.ends_at, s.revised_start_at,
                 s.status, s.capacity, s.booked_count, s.last_token, s.current_token,
                 s.current_started_at, s.consultation_minutes,
                 f.id as facility_id, f.name as facility_name, f.type as facility_type, f.is_suspended,
                 d.id as doctor_id, d.name as doctor_name, d.specialty,
                 (select count(*)::integer from banr_private.appointments a where a.session_id = s.id and a.status = 'waiting') as waiting_count,
                 (select count(*)::integer from banr_private.appointments a where a.session_id = s.id and a.status = 'serving') as serving_count
          from public.opd_sessions s
          join public.doctors d on d.id = s.doctor_id
          join public.facilities f on f.id = d.facility_id
          where not f.is_demo
            and s.ends_at > now() - interval '6 hours'
            and (v_facility is null or f.id = v_facility)
            and (v_status is null or s.status = v_status)
          order by s.starts_at asc
          limit v_limit offset v_offset
        ) row
      )
    );

  when 'opd_set_status' then
    v_sess := (p_data->>'session_id')::uuid;
    if coalesce(p_data->>'status', '') not in ('paused', 'closed') then
      raise exception 'Admins may only pause or close an active OPD session.';
    end if;
    perform 1 from public.opd_sessions where id = v_sess and status <> 'closed' for update;
    if not found then raise exception 'Matching active OPD session not found.'; end if;
    if p_data->>'status' = 'closed' then
      update banr_private.appointments set status = 'cancelled' where session_id = v_sess and status in ('waiting', 'serving');
      update public.opd_sessions set status = 'closed', current_started_at = null where id = v_sess;
    else
      update public.opd_sessions set status = 'paused' where id = v_sess and status = 'open';
      if not found then raise exception 'Only an open OPD session can be paused.'; end if;
    end if;
    insert into banr_private.admin_activity_logs (actor_username, module, action, target_id, details)
    values (v_actor, 'opd', 'opd_' || (p_data->>'status'), v_sess::text, jsonb_build_object('reason', nullif(trim(coalesce(p_data->>'reason', '')), '')));
    return jsonb_build_object('ok', true);

  when 'subscriptions_list' then
    return jsonb_build_object(
      'plans', (
        select coalesce(jsonb_agg(jsonb_build_object('id', id, 'name', details->>'name', 'price', details->'price', 'currency', details->>'currency', 'cycle', details->>'cycle', 'active', active) order by details->>'name'), '[]'::jsonb)
        from banr_private.onboarding_plans
      ),
      'items', (
        select coalesce(jsonb_agg(to_jsonb(row) order by row.facility_name), '[]'::jsonb)
        from (
          select f.id as facility_id, f.name as facility_name, f.type, f.booking_enabled, f.is_suspended,
                 fs.plan_id, fs.status, fs.billing_reference, fs.current_period_end, fs.notes, fs.updated_at,
                 p.details->>'name' as plan_name
          from public.facilities f
          left join banr_private.facility_subscriptions fs on fs.facility_id = f.id
          left join banr_private.onboarding_plans p on p.id = fs.plan_id
          where not f.is_demo and f.merged_into is null and (not f.directory_only or fs.facility_id is not null or f.booking_enabled)
          order by f.name
        ) row
      )
    );

  when 'subscription_save' then
    if v_facility is null or not exists(select 1 from public.facilities where id = v_facility and not is_demo and merged_into is null) then
      raise exception 'Choose a valid facility.';
    end if;
    if coalesce(p_data->>'status', '') not in ('trial', 'active', 'past_due', 'cancelled') then
      raise exception 'Choose trial, active, past_due, or cancelled.';
    end if;
    insert into banr_private.facility_subscriptions (facility_id, plan_id, status, billing_reference, current_period_end, notes, updated_at)
    values (
      v_facility,
      nullif(p_data->>'plan_id', '')::uuid,
      p_data->>'status',
      nullif(trim(coalesce(p_data->>'billing_reference', '')), ''),
      nullif(p_data->>'current_period_end', '')::timestamptz,
      nullif(trim(coalesce(p_data->>'notes', '')), ''),
      now()
    )
    on conflict (facility_id) do update
      set plan_id = excluded.plan_id,
          status = excluded.status,
          billing_reference = excluded.billing_reference,
          current_period_end = excluded.current_period_end,
          notes = excluded.notes,
          updated_at = now();
    insert into banr_private.admin_activity_logs (actor_username, module, action, target_id, details)
    values (v_actor, 'subscriptions', 'subscription_save', v_facility, jsonb_build_object('status', p_data->>'status'));
    return jsonb_build_object('ok', true);

  when 'support_list' then
    return jsonb_build_object(
      'items', (
        select coalesce(jsonb_agg(to_jsonb(row) order by row.created_at desc), '[]'::jsonb)
        from (
          select t.id, t.user_id, u.email as user_email, t.category, t.subject, t.message,
                 t.status, t.admin_response, t.created_at, t.updated_at
          from banr_private.support_tickets t
          left join auth.users u on u.id = t.user_id
          where (v_status is null or t.status = v_status)
            and (v_search is null or strpos(lower(concat_ws(' ', t.subject, t.message, t.category, u.email)), v_search) > 0)
          order by t.created_at desc
          limit v_limit offset v_offset
        ) row
      )
    );

  when 'support_update' then
    v_id := (p_data->>'id')::uuid;
    if coalesce(p_data->>'status', '') not in ('Open', 'In Progress', 'Resolved') then
      raise exception 'Invalid support status.';
    end if;
    update banr_private.support_tickets
    set status = p_data->>'status',
        admin_response = nullif(trim(coalesce(p_data->>'admin_response', '')), ''),
        updated_at = now()
    where id = v_id;
    if not found then raise exception 'Support ticket not found.'; end if;
    insert into banr_private.directory_audit (action, subject) values ('support_' || lower(replace(p_data->>'status', ' ', '_')), v_id::text);
    insert into banr_private.admin_activity_logs (actor_username, module, action, target_id, details)
    values (v_actor, 'support', 'support_update', v_id::text, jsonb_build_object('status', p_data->>'status'));
    return jsonb_build_object('ok', true);

  when 'platform_settings_get' then
    return coalesce(
      (select value from banr_private.platform_settings where singleton),
      jsonb_build_object(
        'pause_new_bookings', false,
        'pause_provider_onboarding', false,
        'maintenance_notice', '',
        'default_advance_days', 7,
        'default_consultation_minutes', 10,
        'support_phone', ''
      )
    );

  when 'platform_settings_save' then
    if coalesce((p_data->>'default_advance_days')::integer, -1) not between 0 and 90
       or coalesce((p_data->>'default_consultation_minutes')::integer, 0) not between 1 and 180 then
      raise exception 'Advance days must be 0-90 and default consultation minutes 1-180.';
    end if;
    insert into banr_private.platform_settings (singleton, value)
    values (
      true,
      jsonb_build_object(
        'pause_new_bookings', coalesce((p_data->>'pause_new_bookings')::boolean, false),
        'pause_provider_onboarding', coalesce((p_data->>'pause_provider_onboarding')::boolean, false),
        'maintenance_notice', left(trim(coalesce(p_data->>'maintenance_notice', '')), 280),
        'default_advance_days', (p_data->>'default_advance_days')::integer,
        'default_consultation_minutes', (p_data->>'default_consultation_minutes')::integer,
        'support_phone', left(trim(coalesce(p_data->>'support_phone', '')), 24)
      )
    )
    on conflict (singleton) do update set value = excluded.value;
    insert into banr_private.admin_activity_logs (actor_username, module, action, target_id)
    values (v_actor, 'settings', 'platform_settings_save', 'platform');
    return jsonb_build_object('ok', true);

  when 'audit_list' then
    return jsonb_build_object(
      'items', (
        select coalesce(jsonb_agg(to_jsonb(row) order by row.at desc), '[]'::jsonb)
        from (
          select * from (
            select actor_username as actor, module, action, target_id as subject, details, created_at as at
            from banr_private.admin_activity_logs
            union all
            select 'admin' as actor, 'directory' as module, action, subject, '{}'::jsonb as details, at
            from banr_private.directory_audit
          ) combined
          where (nullif(p_data->>'module', '') is null or combined.module = p_data->>'module')
            and (v_search is null or strpos(lower(concat_ws(' ', combined.actor, combined.module, combined.action, combined.subject)), v_search) > 0)
          order by combined.at desc
          limit v_limit offset v_offset
        ) row
      )
    );

  else
    raise exception 'Unknown Super Admin operation.';
  end case;
end;
$$;
revoke all on function public.banr_admin_ops(text,text,jsonb) from public, anon, authenticated;
-- Existing Admin UI intentionally exchanges verified login for a short-lived bearer token.
grant execute on function public.banr_admin_ops(text,text,jsonb) to anon, authenticated;
commit;
