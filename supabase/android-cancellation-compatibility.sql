-- Backward-compatible RPC name used by BANR Android.
-- Deploy only after testing and confirming the existing ownership-checking RPC.
begin;
create or replace function public.banr_patient_cancel_appointment(p_appointment uuid)
returns void
language sql
security invoker
set search_path = ''
as $function$
  select public.banr_cancel_appointment(p_appointment);
$function$;
revoke all on function public.banr_patient_cancel_appointment(uuid) from public, anon, authenticated;
grant execute on function public.banr_patient_cancel_appointment(uuid) to authenticated;
commit;
