-- Minicoy Connect: the Admin app (separate APK, one owner account only).
--  * private.is_owner(): the single owner account allowed to use admin functions.
--  * Businesses need the owner's approval before anyone else can see them.
--  * Anonymous install counting (random id per install, no account link).
--  * Owner-only dashboard, user list, business review and broadcast functions.

-- ------------------------------------------------------------------ owner
create table if not exists private.settings (key text primary key, value text not null);
insert into private.settings (key, value) values ('owner_id', '79065da8-ffc5-447d-97c7-eb418334d80a')
on conflict (key) do nothing;

create or replace function private.is_owner() returns boolean
language sql stable security definer set search_path = '' as $$
  select coalesce((select auth.uid())::text = (select value from private.settings where key = 'owner_id'), false)
$$;

-- The Admin app asks this after sign-in and refuses anyone else.
create or replace function public.am_i_owner() returns boolean
language sql stable security definer set search_path = '' as $$ select private.is_owner() $$;
revoke all on function public.am_i_owner() from public, anon;
grant execute on function public.am_i_owner() to authenticated;

-- For the push-send Edge Function (service role only): who gets "new business waiting".
create or replace function public.app_owner_id() returns uuid
language sql stable security definer set search_path = '' as $$
  select value::uuid from private.settings where key = 'owner_id'
$$;
revoke all on function public.app_owner_id() from public, anon, authenticated;
grant execute on function public.app_owner_id() to service_role;

-- ------------------------------------------------------------------ business approval
alter table public.businesses
  add column if not exists status text not null default 'pending',
  add column if not exists review_note text,
  add column if not exists reviewed_at timestamptz;
alter table public.businesses drop constraint if exists businesses_status_check;
alter table public.businesses add constraint businesses_status_check check (status in ('pending', 'approved', 'rejected'));
create index if not exists businesses_status_idx on public.businesses (status, created_at desc);

create or replace function private.guard_business()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if (select auth.uid()) is not null then
    if not private.is_staff() then
      if (tg_op = 'INSERT' and new.verified) or (tg_op = 'UPDATE' and new.verified is distinct from old.verified) then
        raise exception 'Only admins can verify a business.';
      end if;
    end if;
    -- Only the owner account (Admin app) approves or rejects.
    if not private.is_owner() then
      if tg_op = 'INSERT' then
        new.status := 'pending'; new.review_note := null; new.reviewed_at := null;
      elsif new.status is distinct from old.status or new.review_note is distinct from old.review_note
            or new.reviewed_at is distinct from old.reviewed_at then
        raise exception 'Only the app owner can approve businesses.';
      elsif old.status = 'rejected' then
        -- The business owner fixed it: send it back for review.
        new.status := 'pending'; new.review_note := null; new.reviewed_at := null;
      end if;
    end if;
  end if;
  if tg_op = 'UPDATE' then
    new.owner_id := old.owner_id;
    new.updated_at := now();
  else
    if (select count(*) from public.businesses where owner_id = new.owner_id) >= 5 then
      raise exception 'You can add up to 5 businesses.';
    end if;
  end if;
  return new;
end $$;

-- Hidden until approved, except from its own owner and staff.
drop policy if exists "businesses readable" on public.businesses;
create policy "businesses readable" on public.businesses for select to authenticated
  using (not private.blocked_me(owner_id)
         and (status = 'approved' or owner_id = (select auth.uid()) or (select private.is_staff())));
-- (business_items and offers check businesses through RLS, so they hide with it.)

-- No orders for a business that isn't approved.
create or replace function private.guard_order_business()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if (select status from public.businesses where id = new.business_id) is distinct from 'approved' then
    raise exception 'This restaurant isn''t available yet.';
  end if;
  return new;
end $$;
drop trigger if exists guard_order_business on public.orders;
create trigger guard_order_business before insert on public.orders
  for each row execute function private.guard_order_business();

-- Notifications: owner hears about new businesses; the business owner hears the decision.
create or replace function private.push_on_business()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if tg_op = 'INSERT' or (old.status <> 'pending' and new.status = 'pending') then
    perform private.push_event('business_pending', new.id::text);
  elsif new.status is distinct from old.status and new.status in ('approved', 'rejected') then
    perform private.push_event('business_reviewed', new.id::text);
  end if;
  return null;
end $$;
drop trigger if exists push_on_business on public.businesses;
create trigger push_on_business after insert or update of status on public.businesses  -- widened in 0018
  for each row execute function private.push_on_business();

create or replace function public.admin_review_business(business uuid, approve boolean, note text default null)
returns void language plpgsql security definer set search_path = '' as $$
begin
  if not private.is_owner() then raise exception 'Owner only'; end if;
  update public.businesses
     set status = case when approve then 'approved' else 'rejected' end,
         review_note = case when approve then null else nullif(btrim(coalesce(note, '')), '') end,
         reviewed_at = now()
   where id = business;
  if not found then raise exception 'Business not found'; end if;
end $$;
revoke all on function public.admin_review_business(uuid, boolean, text) from public, anon;
grant execute on function public.admin_review_business(uuid, boolean, text) to authenticated;

-- ------------------------------------------------------------------ anonymous installs
create table if not exists public.app_installs (
  install_id    uuid primary key,
  first_seen    timestamptz not null default now(),
  last_seen     timestamptz not null default now(),
  version_code  int,
  version_name  text,
  sdk           int
);
create table if not exists public.app_install_days (
  install_id uuid not null references public.app_installs (install_id) on delete cascade,
  day        date not null,
  primary key (install_id, day)
);
alter table public.app_installs enable row level security;
alter table public.app_install_days enable row level security;
-- No policies: only the functions below touch these tables.

create or replace function public.ping_install(install uuid, version_code int, version_name text, sdk int)
returns void language plpgsql security definer set search_path = '' as $$
declare today date := (now() at time zone 'Asia/Kolkata')::date;
begin
  if install is null then return; end if;
  insert into public.app_installs (install_id, version_code, version_name, sdk)
  values (install, version_code, left(version_name, 20), sdk)
  on conflict (install_id) do update
    set last_seen = now(), version_code = excluded.version_code,
        version_name = excluded.version_name, sdk = excluded.sdk;
  insert into public.app_install_days (install_id, day) values (install, today) on conflict do nothing;
end $$;
revoke all on function public.ping_install(uuid, int, text, int) from public;
grant execute on function public.ping_install(uuid, int, text, int) to anon, authenticated;

-- ------------------------------------------------------------------ dashboard
create or replace function public.admin_dashboard() returns jsonb
language plpgsql stable security definer set search_path = '' as $$
declare today date := (now() at time zone 'Asia/Kolkata')::date; out jsonb;
begin
  if not private.is_owner() then raise exception 'Owner only'; end if;
  select jsonb_build_object(
    'installs_total',   (select count(*) from public.app_installs),
    'active_today',     (select count(*) from public.app_install_days where day = today),
    'active_7d',        (select count(distinct install_id) from public.app_install_days where day > today - 7),
    'active_30d',       (select count(distinct install_id) from public.app_install_days where day > today - 30),
    'installs_by_day',  coalesce((select jsonb_agg(jsonb_build_object('day', d::date, 'count',
                          (select count(*) from public.app_install_days x where x.day = d::date)) order by d)
                          from generate_series(today - 13, today, interval '1 day') d), '[]'::jsonb),
    'versions',         coalesce((select jsonb_agg(jsonb_build_object('version', v.version_name, 'count', v.n) order by v.n desc)
                          from (select coalesce(version_name, '?') version_name, count(*) n from public.app_installs
                                where last_seen > now() - interval '30 days' group by 1) v), '[]'::jsonb),
    'users_total',      (select count(*) from public.profiles),
    'users_new_7d',     (select count(*) from public.profiles where created_at > now() - interval '7 days'),
    'users_online_24h', (select count(*) from public.profiles where last_seen_at > now() - interval '24 hours'),
    'users_suspended',  (select count(*) from public.profiles where suspended),
    'by_village',       coalesce((select jsonb_agg(jsonb_build_object('village', v.village, 'count', v.n) order by v.n desc)
                          from (select coalesce(village, 'Not set') village, count(*) n from public.profiles group by 1) v), '[]'::jsonb),
    'posts_total',      (select count(*) from public.posts),
    'posts_7d',         (select count(*) from public.posts where created_at > now() - interval '7 days'),
    'comments_total',   (select count(*) from public.comments),
    'messages_7d',      (select count(*) from public.messages where created_at > now() - interval '7 days'),
    'orders_total',     (select count(*) from public.orders),
    'orders_7d',        (select count(*) from public.orders where created_at > now() - interval '7 days'),
    'businesses_pending',  (select count(*) from public.businesses where status = 'pending'),
    'businesses_approved', (select count(*) from public.businesses where status = 'approved'),
    'listings_active',  (select count(*) from public.classifieds where status = 'active'),
    'reports_open',     (select count(*) from public.reports where status = 'open'),
    'push_devices',     (select count(*) from public.push_devices)
  ) into out;
  return out;
end $$;
revoke all on function public.admin_dashboard() from public, anon;
grant execute on function public.admin_dashboard() to authenticated;

-- ------------------------------------------------------------------ users
create or replace function public.admin_users(search text default null, lim int default 50)
returns table (id uuid, full_name text, username text, village text, avatar_url text, role text,
               suspended boolean, created_at timestamptz, last_seen_at timestamptz, posts int)
language plpgsql stable security definer set search_path = '' as $$
declare q text := nullif(btrim(lower(coalesce(search, ''))), '');
begin
  if not private.is_owner() then raise exception 'Owner only'; end if;
  return query
  select p.id, p.full_name, p.username, p.village, p.avatar_url, p.role, p.suspended, p.created_at, p.last_seen_at,
         (select count(*)::int from public.posts x where x.author_id = p.id)
  from public.profiles p
  where q is null or lower(p.full_name) like '%' || q || '%' or lower(coalesce(p.username, '')) like '%' || ltrim(q, '@') || '%'
  order by p.created_at desc
  limit least(greatest(coalesce(lim, 50), 1), 200);
end $$;
revoke all on function public.admin_users(text, int) from public, anon;
grant execute on function public.admin_users(text, int) to authenticated;

-- ------------------------------------------------------------------ broadcast
create table if not exists public.broadcasts (
  id         bigserial primary key,
  title      text not null check (char_length(title) between 1 and 60),
  body       text not null check (char_length(body) between 1 and 200),
  created_at timestamptz not null default now()
);
alter table public.broadcasts enable row level security;

create or replace function public.admin_broadcast(title text, body text) returns bigint
language plpgsql security definer set search_path = '' as $$
declare bid bigint;
begin
  if not private.is_owner() then raise exception 'Owner only'; end if;
  if (select count(*) from public.broadcasts where created_at > now() - interval '10 minutes') > 0 then
    raise exception 'Please wait 10 minutes between announcements to everyone.';
  end if;
  insert into public.broadcasts (title, body) values (btrim(title), btrim(body)) returning id into bid;
  perform private.push_event('broadcast', bid::text);
  return bid;
end $$;
revoke all on function public.admin_broadcast(text, text) from public, anon;
grant execute on function public.admin_broadcast(text, text) to authenticated;

create or replace function public.admin_broadcasts() returns setof public.broadcasts
language plpgsql stable security definer set search_path = '' as $$
begin
  if not private.is_owner() then raise exception 'Owner only'; end if;
  return query select * from public.broadcasts order by id desc limit 20;
end $$;
revoke all on function public.admin_broadcasts() from public, anon;
grant execute on function public.admin_broadcasts() to authenticated;
