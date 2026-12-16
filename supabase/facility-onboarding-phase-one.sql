CREATE OR REPLACE FUNCTION public.banr_onboarding_profile(p_action text, p_data jsonb DEFAULT '{}'::jsonb)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
 uid uuid:=auth.uid(); u auth.users%rowtype; r banr_private.onboarding_requests%rowtype;
 plan_data jsonb; profile_data jsonb; path text;
begin
 if uid is null then raise exception 'Sign in to continue.'; end if;
 select * into u from auth.users where id=uid and email_confirmed_at is not null;
 if not found then raise exception 'Confirm your email first.'; end if;
 select * into r from banr_private.onboarding_requests where user_id=uid for update;
 if not found and p_action='claim' then
   select * into r from banr_private.onboarding_requests
   where email=lower(u.email) and user_id is null and token_expires>now()
     and ((token_hash=extensions.digest(p_data->>'token','sha256') and status in ('Link Opened','Registered'))
       or (nullif(p_data->>'token','') is null and status='Registered')) for update;
   if found then
     if r.status='Link Opened' then perform banr_private.onboarding_step(r.id,'Registered'); end if;
     update banr_private.onboarding_requests set user_id=uid,token_hash=null,token_expires=null where id=r.id;
     perform banr_private.onboarding_step(r.id,'Email Verified');
     r.status:='Email Verified';
   end if;
 end if;
 if r.id is null then return null; end if;
 if p_action in ('save','submit') then
   if r.status not in ('Email Verified','Profile Completed') then raise exception 'This application is locked for review.'; end if;
   profile_data:=p_data->'profile';
   if jsonb_typeof(profile_data) is distinct from 'object' or octet_length(profile_data::text)>60000 then raise exception 'Invalid profile.'; end if;
   if exists(select 1 from unnest(array['doctors','photos','documents']) k
     where profile_data ? k and jsonb_typeof(profile_data->k) <> 'array') then raise exception 'Invalid profile fields.'; end if;
   select details||jsonb_build_object('id',id) into plan_data from banr_private.onboarding_plans where id=nullif(p_data->>'plan_id','')::uuid and active;
   if plan_data is null and r.plan->>'id'=p_data->>'plan_id' then plan_data:=r.plan; end if;
   if p_action='submit' then
     if u.phone_confirmed_at is null or '+'||ltrim(coalesce(u.phone,''),'+')<>r.phone then raise exception 'Verify the request phone number first.'; end if;
     if plan_data is null or coalesce(profile_data->>'type','') not in ('Clinic','Hospital')
       or exists(select 1 from unnest(array['address','area','license','specialties','hours']) k where nullif(trim(profile_data->>k),'') is null)
       or length(profile_data->>'address')>500 or length(profile_data->>'license')>120
       or coalesce(profile_data->>'latitude','') !~ '^-?[0-9]+([.][0-9]+)?$'
       or coalesce(profile_data->>'longitude','') !~ '^-?[0-9]+([.][0-9]+)?$'
       or (profile_data->>'latitude')::numeric not between -90 and 90 or (profile_data->>'longitude')::numeric not between -180 and 180
       or jsonb_typeof(profile_data->'doctors') is distinct from 'array'
       or jsonb_typeof(profile_data->'photos') is distinct from 'array'
       or jsonb_typeof(profile_data->'documents') is distinct from 'array' then raise exception 'Complete all profile fields and choose a plan.'; end if;
     if profile_data->>'type'='Clinic' and jsonb_array_length(profile_data->'doctors')<>1 then
       raise exception 'Clinics must register exactly one doctor.';
     end if;
     if jsonb_array_length(profile_data->'doctors') not between 1 and 100
       or jsonb_array_length(profile_data->'photos') not between 1 and 20
       or jsonb_array_length(profile_data->'documents') not between 1 and 20
       or exists(select 1 from jsonb_array_elements(profile_data->'doctors') d
         where nullif(trim(d->>'name'),'') is null or nullif(trim(d->>'specialty'),'') is null
          or coalesce(d->>'fee','') !~ '^[0-9]{1,6}$' or coalesce(d->>'minutes','') !~ '^[1-9][0-9]{0,2}$') then
       raise exception 'Add valid doctors, photos and license documents.';
     end if;
     for path in select jsonb_array_elements_text(profile_data->'photos'||profile_data->'documents') loop
       if not exists(select 1 from storage.objects where bucket_id='banr-provider-uploads' and name=path and split_part(name,'/',1)=uid::text) then
         raise exception 'An uploaded file could not be verified.';
       end if;
     end loop;
   end if;
   update banr_private.onboarding_requests set profile=profile_data,plan=plan_data where id=r.id returning * into r;
   if p_action='submit' then
     perform banr_private.onboarding_step(r.id,'Profile Completed');
     perform banr_private.onboarding_step(r.id,'Pending Approval');
     r.status:='Pending Approval';
   end if;
 end if;
 return jsonb_build_object('id',r.id,'facility',r.facility_name,'phone',r.phone,'status',r.status,
   'profile',r.profile,'plan',r.plan,'reason',r.reason,'phoneVerified',
   u.phone_confirmed_at is not null and '+'||ltrim(coalesce(u.phone,''),'+')=r.phone);
end;
$function$

