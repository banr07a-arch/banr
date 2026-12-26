-- Existing Android support contract, preserving private ticket storage.
begin;
alter table banr_private.support_tickets
  add column if not exists category text not null default 'general',
  add column if not exists admin_response text,
  add column if not exists updated_at timestamptz not null default now();

alter table banr_private.support_tickets enable row level security;
create policy banr_support_ticket_own_read on banr_private.support_tickets
  for select to authenticated using (user_id = (select auth.uid()));
grant select on banr_private.support_tickets to authenticated;

create or replace view public.support_requests
  with (security_barrier = true, security_invoker = true) as
  select id, user_id, category, subject, message, status, admin_response, created_at, updated_at
  from banr_private.support_tickets
  where user_id = auth.uid();

create or replace function banr_private.support_requests_insert()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := auth.uid();
  v_sub text := trim(coalesce(new.subject, ''));
  v_msg text := trim(coalesce(new.message, ''));
  v_cat text := coalesce(nullif(trim(coalesce(new.category, '')), ''), 'general');
  v_row banr_private.support_tickets%rowtype;
begin
  if v_uid is null then
    raise exception 'Sign in to submit a support request.';
  end if;
  if length(v_sub) not between 3 and 160 or length(v_msg) not between 10 and 2000 then
    raise exception 'Enter a short subject and describe your issue.';
  end if;
  insert into banr_private.support_tickets (user_id, category, subject, message)
  values (v_uid, left(v_cat, 60), left(v_sub, 160), left(v_msg, 2000))
  returning * into v_row;
  new.id := v_row.id;
  new.user_id := v_row.user_id;
  new.category := v_row.category;
  new.subject := v_row.subject;
  new.message := v_row.message;
  new.status := v_row.status;
  new.admin_response := v_row.admin_response;
  new.created_at := v_row.created_at;
  new.updated_at := v_row.updated_at;
  return new;
end;
$$;

revoke all on function banr_private.support_requests_insert() from public, anon, authenticated;
create trigger support_requests_insert_trg
  instead of insert on public.support_requests
  for each row execute function banr_private.support_requests_insert();

revoke all on public.support_requests from public, anon, authenticated;
grant select, insert (category, subject, message) on public.support_requests to authenticated;

commit;
