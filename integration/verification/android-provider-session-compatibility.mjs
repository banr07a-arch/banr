import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { PGlite } from '@electric-sql/pglite';
const db = new PGlite();
const id = n => '00000000-0000-0000-0000-' + String(n).padStart(12,'0');
await db.exec(`
create role anon; create role authenticated;
create schema auth; create schema banr_private;
create function auth.uid() returns uuid language sql stable as $$ select nullif(current_setting('request.jwt.claim.sub',true),'')::uuid $$;
create table public.doctors(id uuid primary key,facility_id text);
create table public.opd_sessions(id uuid primary key,doctor_id uuid);
create table public.patient_profiles(user_id uuid primary key,name text,age int,sex text);
create table banr_private.provider_staff(user_id uuid,facility_id text);
create table banr_private.appointments(id uuid primary key,session_id uuid,patient_id uuid, token integer, source text,status text,walkin_name text,walkin_age integer,walkin_sex text);
insert into public.doctors values ('${id(101)}','a'),('${id(102)}','b');
insert into public.opd_sessions values ('${id(201)}','${id(101)}'),('${id(202)}','${id(102)}'),('${id(203)}','${id(101)}');
insert into public.patient_profiles values ('${id(301)}','Synthetic patient',35,'F');
insert into banr_private.provider_staff values ('${id(401)}','a'),('${id(402)}','b');
insert into banr_private.appointments values
('${id(1)}','${id(201)}','${id(301)}',2,'online','waiting',null,null,null),
('${id(2)}','${id(201)}',null,1,'walkin','waiting','Synthetic walk-in',41,'M'),
('${id(3)}','${id(202)}',null,1,'walkin','waiting','Other facility',50,'M'),
('${id(4)}','${id(203)}',null,1,'walkin','waiting','Other session',55,'F');
`);
const patch = await readFile(new URL('../../supabase/android-provider-session-compatibility.sql',import.meta.url),'utf8');
await db.exec(patch); await db.exec(patch);
assert.equal((await db.query("select has_function_privilege('anon','public.banr_provider_session_appointments(uuid)','execute') as permitted")).rows[0].permitted,false);
await db.exec("set role authenticated");
const list = session => db.query("select * from public.banr_provider_session_appointments($1::uuid)",[id(session)]);
await assert.rejects(list(201),/Session access required/);
await db.query("select set_config('request.jwt.claim.sub',$1,false)",[id(401)]);
const rows=(await list(201)).rows;
assert.deepEqual(rows.map(x=>x.token),[1,2]);
assert.deepEqual(rows.map(x=>x.patient_name),['Synthetic walk-in','Synthetic patient']);
assert.deepEqual(Object.keys(rows[0]).sort(),['id','patient_age','patient_name','patient_sex','source','status','token']);
await assert.rejects(list(202),/Session access required/);
assert.deepEqual((await list(203)).rows.map(x=>x.patient_name),['Other session']);
await db.query("select set_config('request.jwt.claim.sub',$1,false)",[id(999)]);
await assert.rejects(list(201),/Session access required/);
await db.close();
console.log('PASS: authorized facility and selected-session scope, anonymous and nonstaff denial, online/walk-in order, minimal output, repeatable patch');
