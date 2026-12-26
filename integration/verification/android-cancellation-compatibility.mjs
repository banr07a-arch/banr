import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { PGlite } from '@electric-sql/pglite';
const db = new PGlite();
await db.exec(`
create role anon; create role authenticated;
create schema auth; create schema banr_private;
create function auth.uid() returns uuid language sql stable as $$ select nullif(current_setting('request.jwt.claim.sub', true),'')::uuid $$;
grant usage on schema auth to authenticated;
create table public.opd_sessions(id uuid primary key,status text,ends_at timestamptz,booked_count integer);
create table banr_private.appointments(id uuid primary key,session_id uuid,patient_id uuid,source text,status text);
create function public.banr_cancel_appointment(p_appointment uuid) returns void language plpgsql security definer set search_path to '' as $function$
declare s_id uuid; s public.opd_sessions%rowtype;
begin
 select session_id into s_id from banr_private.appointments where id=p_appointment and patient_id=auth.uid() and source='online';
 if not found then raise exception 'Appointment not found.'; end if;
 select * into s from public.opd_sessions where id=s_id for update;
 if s.status not in ('scheduled','late') or s.ends_at<=now() then raise exception 'Online cancellation closes when the OPD starts. Contact reception.'; end if;
 update banr_private.appointments set status='cancelled' where id=p_appointment and status='waiting' and patient_id=auth.uid();
 if not found then raise exception 'This appointment cannot be cancelled.'; end if;
 update public.opd_sessions set booked_count=booked_count-1 where id=s_id;
end;
$function$;
revoke all on function public.banr_cancel_appointment(uuid) from public,anon,authenticated;
grant execute on function public.banr_cancel_appointment(uuid) to authenticated;
insert into public.opd_sessions values ('00000000-0000-0000-0000-000000000010','scheduled',now()+interval '1 day',2),('00000000-0000-0000-0000-000000000020','started',now()+interval '1 day',1);
insert into banr_private.appointments values
('00000000-0000-0000-0000-000000000001','00000000-0000-0000-0000-000000000010','00000000-0000-0000-0000-000000000100','online','waiting'),
('00000000-0000-0000-0000-000000000002','00000000-0000-0000-0000-000000000010','00000000-0000-0000-0000-000000000200','online','waiting'),
('00000000-0000-0000-0000-000000000003','00000000-0000-0000-0000-000000000020','00000000-0000-0000-0000-000000000100','online','waiting');
`);
const patch=await readFile(new URL('../../supabase/android-cancellation-compatibility.sql', import.meta.url),'utf8');
await db.exec(patch); await db.exec(patch);
assert.equal((await db.query("select has_function_privilege('anon','public.banr_patient_cancel_appointment(uuid)','execute') as allowed")).rows[0].allowed,false);
assert.equal((await db.query("select has_function_privilege('authenticated','public.banr_patient_cancel_appointment(uuid)','execute') as allowed")).rows[0].allowed,true);
await db.exec("set role authenticated; select set_config('request.jwt.claim.sub','00000000-0000-0000-0000-000000000100',false)");
const call = (i) => db.query("select public.banr_patient_cancel_appointment($1::uuid)",[`00000000-0000-0000-0000-00000000000${i}`]);
await assert.rejects(call(2), /Appointment not found/);
await assert.rejects(call(3), /Online cancellation closes/);
await call(1); await assert.rejects(call(1), /cannot be cancelled/);
await db.exec('reset role');
assert.deepEqual((await db.query("select status from banr_private.appointments order by id")).rows.map(x=>x.status),['cancelled','waiting','waiting']);
assert.deepEqual((await db.query("select booked_count from public.opd_sessions order by id")).rows.map(x=>x.booked_count),[1,1]);
await db.close();
console.log('PASS: SQL idempotent; permission isolation; owner-only cancellation; OPD start restriction; double-cancellation blocked; booking count preserved');
