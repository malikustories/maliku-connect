-- Minicoy Connect: push notifications through Firebase Cloud Messaging.
-- Each phone registers its FCM token with its own on/off choices. Database triggers hand each
-- new event (message, order, order status, birthday wish, Minicoy ship update) to the push-send
-- Edge Function, which works out who to tell, respects mutes and blocks, and sends.

create table if not exists public.push_devices (
  token       text primary key check (char_length(token) between 20 and 4096),
  user_id     uuid not null references public.profiles (id) on delete cascade,
  messages    boolean not null default true,
  orders      boolean not null default true,
  birthdays   boolean not null default true,
  ships       boolean not null default false,
  updated_at  timestamptz not null default now()
);
create index if not exists push_devices_user_idx on public.push_devices (user_id);
alter table public.push_devices enable row level security;
drop policy if exists "see my devices" on public.push_devices;
create policy "see my devices" on public.push_devices for select to authenticated using (user_id = (select auth.uid()));
-- Written only through the functions below (a token moves to whoever is signed in on that phone).
revoke insert, update, delete on public.push_devices from anon, authenticated;

create or replace function public.register_push_device(device_token text, want_messages boolean default true, want_orders boolean default true,
                                                       want_birthdays boolean default true, want_ships boolean default false)
returns void language plpgsql security definer set search_path = '' as $$
declare me uuid := (select auth.uid());
begin
  if me is null then raise exception 'Please log in again.'; end if;
  insert into public.push_devices as d (token, user_id, messages, orders, birthdays, ships, updated_at)
  values (device_token, me, want_messages, want_orders, want_birthdays, want_ships, now())
  on conflict (token) do update set user_id = me, messages = excluded.messages, orders = excluded.orders,
    birthdays = excluded.birthdays, ships = excluded.ships, updated_at = now();
  -- One person keeps at most 10 phones; the oldest registrations go first.
  delete from public.push_devices d2 where d2.user_id = me and d2.token not in (
    select p.token from public.push_devices p where p.user_id = me order by p.updated_at desc limit 10);
end $$;

create or replace function public.unregister_push_device(device_token text)
returns void language sql security definer set search_path = '' as $$
  delete from public.push_devices d where d.token = device_token and d.user_id = (select auth.uid());
$$;
revoke execute on function public.register_push_device(text, boolean, boolean, boolean, boolean) from public, anon;
revoke execute on function public.unregister_push_device(text) from public, anon;
grant execute on function public.register_push_device(text, boolean, boolean, boolean, boolean) to authenticated;
grant execute on function public.unregister_push_device(text) to authenticated;

-- Hand an event to the push-send Edge Function (pg_net sends it after the transaction commits).
create or replace function private.push_event(kind text, ref text)
returns void language plpgsql security definer set search_path = '' as $$
begin
  perform net.http_post(
    url := 'https://vbupaojaacznzjttcurn.supabase.co/functions/v1/push-send',
    headers := jsonb_build_object(
      'Content-Type', 'application/json',
      'x-cleanup-token', (select decrypted_secret from vault.decrypted_secrets where name = 'storage_cleanup_token')),
    body := jsonb_build_object('kind', kind, 'ref', ref),
    timeout_milliseconds := 15000
  );
exception when others then
  -- A notification must never block the message, order or wish itself.
  null;
end $$;

create or replace function private.push_on_message() returns trigger language plpgsql security definer set search_path = '' as $$
begin perform private.push_event('message', new.id::text); return null; end $$;
drop trigger if exists push_on_message on public.messages;
create trigger push_on_message after insert on public.messages for each row execute function private.push_on_message();

create or replace function private.push_on_order() returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if tg_op = 'INSERT' then perform private.push_event('order_new', new.id::text);
  elsif new.status is distinct from old.status then perform private.push_event('order_status', new.id::text);
  end if;
  return null;
end $$;
drop trigger if exists push_on_order on public.orders;
create trigger push_on_order after insert or update of status on public.orders for each row execute function private.push_on_order();

create or replace function private.push_on_wish() returns trigger language plpgsql security definer set search_path = '' as $$
begin perform private.push_event('wish', new.id::text); return null; end $$;
drop trigger if exists push_on_wish on public.birthday_wishes;
create trigger push_on_wish after insert on public.birthday_wishes for each row execute function private.push_on_wish();

create or replace function private.push_on_ship() returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if new.mentions_minicoy then perform private.push_event('ship', new.id::text); end if;
  return null;
end $$;
drop trigger if exists push_on_ship on public.ship_updates;
create trigger push_on_ship after insert on public.ship_updates for each row execute function private.push_on_ship();
