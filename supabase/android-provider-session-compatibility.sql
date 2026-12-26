-- Extracted from the existing integration contract; live schema checked 2026-12-26.
-- Staff access is restricted to the selected session in their own facility.
begin;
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
  if auth.uid() is null or not exists (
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
revoke all on function public.banr_provider_session_appointments(uuid) from public, anon, authenticated;
grant execute on function public.banr_provider_session_appointments(uuid) to authenticated;
commit;
