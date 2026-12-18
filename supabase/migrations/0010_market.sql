-- Minicoy Connect Phase 2A: businesses (restaurants, shops, markets), menu items and products,
-- pickup food orders (cash on collection) and offers that expire on their own.

-- ------------------------------------------------------------------ photos bucket
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('market', 'market', true, 5242880, array['image/jpeg', 'image/png', 'image/webp'])
on conflict (id) do nothing;

drop policy if exists "market upload own" on storage.objects;
create policy "market upload own" on storage.objects for insert to authenticated
  with check (bucket_id = 'market' and (storage.foldername(name))[1] = (select auth.uid())::text);
drop policy if exists "market update own" on storage.objects;
create policy "market update own" on storage.objects for update to authenticated
  using (bucket_id = 'market' and (storage.foldername(name))[1] = (select auth.uid())::text);
drop policy if exists "market delete own" on storage.objects;
create policy "market delete own" on storage.objects for delete to authenticated
  using (bucket_id = 'market' and (storage.foldername(name))[1] = (select auth.uid())::text);

-- ------------------------------------------------------------------ businesses
create table if not exists public.businesses (
  id             uuid primary key default gen_random_uuid(),
  owner_id       uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  kind           text not null check (kind in ('restaurant', 'shop', 'market')),
  name           text not null check (char_length(btrim(name)) between 2 and 80),
  village        text check (village is null or char_length(village) <= 40),
  about          text check (about is null or char_length(about) <= 1000),
  phone          text check (phone is null or phone ~ '^\+?[0-9 ]{6,16}$'),
  whatsapp       text check (whatsapp is null or whatsapp ~ '^\+?[0-9 ]{6,16}$'),
  opens_at       time,
  closes_at      time,
  closed_days    smallint[] not null default '{}' check (closed_days <@ array[0,1,2,3,4,5,6]::smallint[]),
  photos         text[] not null default '{}' check (cardinality(photos) <= 6),
  accepts_orders boolean not null default true,
  verified       boolean not null default false,
  created_at     timestamptz not null default now(),
  updated_at     timestamptz not null default now()
);
create index if not exists businesses_kind_idx on public.businesses (kind, created_at desc);
create index if not exists businesses_owner_idx on public.businesses (owner_id);

create or replace function private.owns_business(b uuid)
returns boolean language sql stable security definer set search_path = '' as $$
  select exists (select 1 from public.businesses where id = b and owner_id = (select auth.uid()));
$$;

-- Only staff verify; the owner can't be changed; at most 5 businesses each.
create or replace function private.guard_business()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if (select auth.uid()) is not null and not private.is_staff() then
    if (tg_op = 'INSERT' and new.verified) or (tg_op = 'UPDATE' and new.verified is distinct from old.verified) then
      raise exception 'Only admins can verify a business.';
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
drop trigger if exists guard_business on public.businesses;
create trigger guard_business before insert or update on public.businesses
  for each row execute function private.guard_business();

alter table public.businesses enable row level security;
drop policy if exists "businesses readable" on public.businesses;
create policy "businesses readable" on public.businesses for select to authenticated
  using (not private.blocked_me(owner_id));
drop policy if exists "add own business" on public.businesses;
create policy "add own business" on public.businesses for insert to authenticated
  with check (owner_id = (select auth.uid()) and (select private.is_active()));
drop policy if exists "edit own business or staff" on public.businesses;
create policy "edit own business or staff" on public.businesses for update to authenticated
  using ((owner_id = (select auth.uid()) and (select private.is_active())) or (select private.is_staff()))
  with check ((owner_id = (select auth.uid()) and (select private.is_active())) or (select private.is_staff()));
drop policy if exists "delete own business or staff" on public.businesses;
create policy "delete own business or staff" on public.businesses for delete to authenticated
  using (owner_id = (select auth.uid()) or (select private.is_staff()));

-- ------------------------------------------------------------------ menu items and products
create table if not exists public.business_items (
  id           uuid primary key default gen_random_uuid(),
  business_id  uuid not null references public.businesses (id) on delete cascade,
  name         text not null check (char_length(btrim(name)) between 1 and 80),
  description  text check (description is null or char_length(description) <= 300),
  price        numeric(10,2) not null check (price >= 0 and price <= 100000),
  unit         text check (unit is null or char_length(unit) <= 20),
  section      text check (section is null or char_length(section) <= 40),
  photo_url    text,
  available    boolean not null default true,
  sort         int not null default 0,
  created_at   timestamptz not null default now()
);
create index if not exists business_items_idx on public.business_items (business_id, section, sort, created_at);

create or replace function private.guard_item_count()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if (select count(*) from public.business_items where business_id = new.business_id) >= 300 then
    raise exception 'A business can list up to 300 items.';
  end if;
  return new;
end $$;
drop trigger if exists guard_item_count on public.business_items;
create trigger guard_item_count before insert on public.business_items
  for each row execute function private.guard_item_count();

alter table public.business_items enable row level security;
drop policy if exists "items readable" on public.business_items;
create policy "items readable" on public.business_items for select to authenticated
  using (exists (select 1 from public.businesses b where b.id = business_id));
drop policy if exists "owner adds items" on public.business_items;
create policy "owner adds items" on public.business_items for insert to authenticated
  with check (private.owns_business(business_id) and (select private.is_active()));
drop policy if exists "owner edits items" on public.business_items;
create policy "owner edits items" on public.business_items for update to authenticated
  using (private.owns_business(business_id) and (select private.is_active()))
  with check (private.owns_business(business_id));
drop policy if exists "owner or staff deletes items" on public.business_items;
create policy "owner or staff deletes items" on public.business_items for delete to authenticated
  using (private.owns_business(business_id) or (select private.is_staff()));

-- ------------------------------------------------------------------ offers
create table if not exists public.offers (
  id           uuid primary key default gen_random_uuid(),
  business_id  uuid not null references public.businesses (id) on delete cascade,
  title        text not null check (char_length(btrim(title)) between 2 and 80),
  details      text check (details is null or char_length(details) <= 500),
  badge        text check (badge is null or char_length(badge) <= 24),
  photo_url    text,
  starts_at    timestamptz not null default now(),
  ends_at      timestamptz not null,
  created_at   timestamptz not null default now(),
  check (ends_at > starts_at and ends_at <= starts_at + interval '90 days')
);
create index if not exists offers_live_idx on public.offers (ends_at desc);
create index if not exists offers_business_idx on public.offers (business_id, ends_at desc);

create or replace function private.guard_offer_count()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if (select count(*) from public.offers where business_id = new.business_id and created_at > now() - interval '1 day') >= 20 then
    raise exception 'A business can post up to 20 offers a day.';
  end if;
  return new;
end $$;
drop trigger if exists guard_offer_count on public.offers;
create trigger guard_offer_count before insert on public.offers
  for each row execute function private.guard_offer_count();

alter table public.offers enable row level security;
drop policy if exists "offers readable" on public.offers;
create policy "offers readable" on public.offers for select to authenticated
  using (exists (select 1 from public.businesses b where b.id = business_id));
drop policy if exists "owner adds offers" on public.offers;
create policy "owner adds offers" on public.offers for insert to authenticated
  with check (private.owns_business(business_id) and (select private.is_active()));
drop policy if exists "owner edits offers" on public.offers;
create policy "owner edits offers" on public.offers for update to authenticated
  using (private.owns_business(business_id) and (select private.is_active()))
  with check (private.owns_business(business_id));
drop policy if exists "owner or staff deletes offers" on public.offers;
create policy "owner or staff deletes offers" on public.offers for delete to authenticated
  using (private.owns_business(business_id) or (select private.is_staff()));

-- ------------------------------------------------------------------ orders (pickup, cash)
create table if not exists public.orders (
  id             uuid primary key default gen_random_uuid(),
  business_id    uuid not null references public.businesses (id) on delete cascade,
  customer_id    uuid not null references public.profiles (id) on delete cascade,
  status         text not null default 'placed'
                 check (status in ('placed', 'accepted', 'rejected', 'ready', 'collected', 'cancelled')),
  note           text check (note is null or char_length(note) <= 300),
  reject_reason  text check (reject_reason is null or char_length(reject_reason) <= 200),
  code           text not null,
  total          numeric(10,2) not null default 0,
  item_count     int not null default 0,
  created_at     timestamptz not null default now(),
  updated_at     timestamptz not null default now(),
  accepted_at    timestamptz,
  ready_at       timestamptz,
  closed_at      timestamptz
);
create index if not exists orders_business_idx on public.orders (business_id, created_at desc);
create index if not exists orders_customer_idx on public.orders (customer_id, created_at desc);

create table if not exists public.order_items (
  id        bigint generated always as identity primary key,
  order_id  uuid not null references public.orders (id) on delete cascade,
  item_id   uuid references public.business_items (id) on delete set null,
  name      text not null,
  price     numeric(10,2) not null,
  qty       int not null check (qty between 1 and 50)
);
create index if not exists order_items_order_idx on public.order_items (order_id);

create or replace function private.can_see_order(o uuid)
returns boolean language sql stable security definer set search_path = '' as $$
  select exists (
    select 1 from public.orders x join public.businesses b on b.id = x.business_id
    where x.id = o and (x.customer_id = (select auth.uid()) or b.owner_id = (select auth.uid()))
  );
$$;

alter table public.orders enable row level security;
alter table public.order_items enable row level security;
-- Read only: orders are written through place_order / set_order_status below.
drop policy if exists "orders for customer or restaurant" on public.orders;
create policy "orders for customer or restaurant" on public.orders for select to authenticated
  using (customer_id = (select auth.uid()) or private.owns_business(business_id));
drop policy if exists "order items with order" on public.order_items;
create policy "order items with order" on public.order_items for select to authenticated
  using (private.can_see_order(order_id));
revoke insert, update, delete on public.orders, public.order_items from anon, authenticated;

create or replace function public.place_order(business uuid, items jsonb, note text default null)
returns uuid language plpgsql security definer set search_path = '' as $$
declare me uuid := (select auth.uid()); b public.businesses; oid uuid; e jsonb; q int; added int;
begin
  if me is null then raise exception 'Please log in again.'; end if;
  if not private.is_active() then raise exception 'Your account is suspended, so you can''t order right now.'; end if;
  select * into b from public.businesses where id = business;
  if b.id is null or b.kind <> 'restaurant' or private.blocked_me(b.owner_id) or private.i_blocked(b.owner_id) then
    raise exception 'This restaurant isn''t available.';
  end if;
  if not b.accepts_orders then raise exception 'This restaurant isn''t taking orders right now.'; end if;
  if b.owner_id = me then raise exception 'You can''t order from your own restaurant.'; end if;
  if (select count(*) from public.orders where customer_id = me and created_at > now() - interval '1 hour') >= 10 then
    raise exception 'You''re doing that very often. Please wait a little and try again.';
  end if;
  if (select count(*) from public.orders where customer_id = me and business_id = business
        and status in ('placed', 'accepted', 'ready')) >= 3 then
    raise exception 'You already have 3 open orders here. Collect or cancel one first.';
  end if;
  if items is null or jsonb_typeof(items) <> 'array' or jsonb_array_length(items) = 0 then
    raise exception 'Add at least one item.';
  end if;
  if jsonb_array_length(items) > 30 then raise exception 'That''s a lot of items. Please split it into two orders.'; end if;

  insert into public.orders (business_id, customer_id, note, code)
  values (business, me, nullif(btrim(coalesce(note, '')), ''), lpad((floor(random() * 10000))::int::text, 4, '0'))
  returning id into oid;

  for e in select * from jsonb_array_elements(items) loop
    q := (e->>'qty')::int;
    if q is null or q < 1 or q > 50 then raise exception 'Quantities must be between 1 and 50.'; end if;
    insert into public.order_items (order_id, item_id, name, price, qty)
    select oid, i.id, i.name, i.price, q from public.business_items i
    where i.id = (e->>'item_id')::uuid and i.business_id = business and i.available;
    get diagnostics added = row_count;
    if added = 0 then
      raise exception 'Something in your order is sold out or no longer on the menu. Please check the menu again.';
    end if;
  end loop;

  update public.orders o set
    total = (select coalesce(sum(price * qty), 0) from public.order_items where order_id = oid),
    item_count = (select coalesce(sum(qty), 0) from public.order_items where order_id = oid)
  where o.id = oid;
  return oid;
end $$;

-- Restaurant: placed -> accepted / rejected, accepted -> ready / rejected, ready -> collected.
-- Customer: placed -> cancelled (until the restaurant accepts).
create or replace function public.set_order_status(order_id uuid, new_status text, reason text default null)
returns void language plpgsql security definer set search_path = '' as $$
declare me uuid := (select auth.uid()); o public.orders; owner uuid; ok boolean := false;
begin
  select * into o from public.orders where id = order_id for update;
  if o.id is null then raise exception 'Order not found.'; end if;
  select owner_id into owner from public.businesses where id = o.business_id;
  if owner = me then
    ok := (o.status = 'placed' and new_status in ('accepted', 'rejected'))
       or (o.status = 'accepted' and new_status in ('ready', 'rejected'))
       or (o.status = 'ready' and new_status = 'collected');
  elsif o.customer_id = me then
    ok := o.status = 'placed' and new_status = 'cancelled';
    if not ok then raise exception 'You can only cancel before the restaurant accepts. Please call them instead.'; end if;
  else
    raise exception 'Order not found.';
  end if;
  if not ok then raise exception 'This order has already moved on. Pull down to refresh.'; end if;
  update public.orders set
    status = new_status,
    reject_reason = case when new_status = 'rejected' then nullif(left(btrim(coalesce(reason, '')), 200), '') end,
    updated_at = now(),
    accepted_at = case when new_status = 'accepted' then now() else accepted_at end,
    ready_at = case when new_status = 'ready' then now() else ready_at end,
    closed_at = case when new_status in ('rejected', 'collected', 'cancelled') then now() else closed_at end
  where id = order_id;
end $$;

revoke execute on function public.place_order(uuid, jsonb, text) from public, anon;
revoke execute on function public.set_order_status(uuid, text, text) from public, anon;
grant execute on function public.place_order(uuid, jsonb, text) to authenticated;
grant execute on function public.set_order_status(uuid, text, text) to authenticated;

-- ------------------------------------------------------------------ photo cleanup
create or replace function private.cleanup_market_photos()
returns trigger language plpgsql security definer set search_path = '' as $$
declare u text; p text;
begin
  if tg_table_name = 'businesses' then
    for u in select unnest(old.photos) except select unnest(case when tg_op = 'DELETE' then '{}'::text[] else new.photos end) loop
      p := private.public_object_path(u, 'market');
      if p is not null then perform private.queue_file('market', p); end if;
    end loop;
  else
    p := private.public_object_path(old.photo_url, 'market');
    if p is not null and (tg_op = 'DELETE' or new.photo_url is distinct from old.photo_url) then
      perform private.queue_file('market', p);
    end if;
  end if;
  return null;
end $$;
drop trigger if exists cleanup_market_photos on public.businesses;
create trigger cleanup_market_photos after delete or update of photos on public.businesses
  for each row execute function private.cleanup_market_photos();
drop trigger if exists cleanup_market_photos on public.business_items;
create trigger cleanup_market_photos after delete or update of photo_url on public.business_items
  for each row execute function private.cleanup_market_photos();
drop trigger if exists cleanup_market_photos on public.offers;
create trigger cleanup_market_photos after delete or update of photo_url on public.offers
  for each row execute function private.cleanup_market_photos();

-- Daily sweep also catches market photos nothing points to (failed saves, crashed uploads).
create or replace function private.queue_orphaned_files()
returns integer language plpgsql security definer set search_path = '' as $$
declare n integer;
begin
  with orphans as (
    select o.bucket_id, o.name from storage.objects o
    where o.created_at < now() - interval '1 day'
      and (
        (o.bucket_id = 'chat-media' and not exists (select 1 from public.messages m where m.attachment_path = o.name))
        or (o.bucket_id = 'post-images' and not exists (
              select 1 from public.posts p where private.public_object_path(p.image_url, 'post-images') = o.name))
        or (o.bucket_id = 'avatars' and not exists (
              select 1 from public.profiles u where private.public_object_path(u.avatar_url, 'avatars') = o.name
                                                or private.public_object_path(u.cover_url, 'avatars') = o.name))
        or (o.bucket_id = 'market'
            and not exists (select 1 from public.businesses b, unnest(b.photos) ph
                            where private.public_object_path(ph, 'market') = o.name)
            and not exists (select 1 from public.business_items i where private.public_object_path(i.photo_url, 'market') = o.name)
            and not exists (select 1 from public.offers f where private.public_object_path(f.photo_url, 'market') = o.name))
      )
    limit 500
  )
  insert into private.storage_cleanup (bucket, path)
  select bucket_id, name from orphans
  on conflict (bucket, path) do nothing;
  get diagnostics n = row_count;
  return n;
end $$;

-- Expired offers stay visible to their owner for 30 days, then go (their photos are queued).
-- Finished orders are kept 180 days.
select cron.unschedule('market-housekeeping') where exists (select 1 from cron.job where jobname = 'market-housekeeping');
select cron.schedule('market-housekeeping', '20 3 * * *', $$
  delete from public.offers where ends_at < now() - interval '30 days';
  delete from public.orders where status in ('rejected', 'collected', 'cancelled') and closed_at < now() - interval '180 days';
$$);

-- ------------------------------------------------------------------ moderation
alter table public.reports drop constraint if exists reports_target_type_check;
alter table public.reports add constraint reports_target_type_check
  check (target_type in ('post', 'comment', 'profile', 'message', 'directory', 'announcement', 'business', 'business_item', 'offer'));

create or replace function public.staff_report_queue(include_closed boolean default false)
returns table (id uuid, target_type text, target_id uuid, reason text, status text, created_at timestamptz,
               reporter_name text, author_id uuid, author_name text, author_suspended boolean, preview text,
               target_exists boolean, report_count integer)
language plpgsql stable security definer set search_path = '' as $$
begin
  if not private.is_staff() then raise exception 'Moderators only'; end if;
  return query
  with t as (
    select r.*,
      case r.target_type
        when 'post' then (select p.author_id from public.posts p where p.id = r.target_id)
        when 'comment' then (select c.author_id from public.comments c where c.id = r.target_id)
        when 'announcement' then (select a.author_id from public.announcements a where a.id = r.target_id)
        when 'directory' then (select d.owner_id from public.directory_entries d where d.id = r.target_id)
        when 'message' then (select m.sender_id from public.messages m where m.id = r.target_id)
        when 'profile' then (select pr.id from public.profiles pr where pr.id = r.target_id)
        when 'business' then (select b.owner_id from public.businesses b where b.id = r.target_id)
        when 'business_item' then (select b.owner_id from public.business_items i join public.businesses b on b.id = i.business_id where i.id = r.target_id)
        when 'offer' then (select b.owner_id from public.offers f join public.businesses b on b.id = f.business_id where f.id = r.target_id)
      end as t_author,
      case r.target_type
        when 'post' then (select p.body from public.posts p where p.id = r.target_id)
        when 'comment' then (select c.body from public.comments c where c.id = r.target_id)
        when 'announcement' then (select a.title || ' — ' || a.body from public.announcements a where a.id = r.target_id)
        when 'directory' then (select d.name || coalesce(' — ' || d.description, '') from public.directory_entries d where d.id = r.target_id)
        when 'message' then (select m.body from public.messages m where m.id = r.target_id)
        when 'profile' then (select coalesce(pr.bio, '') from public.profiles pr where pr.id = r.target_id)
        when 'business' then (select b.name || coalesce(' — ' || b.about, '') from public.businesses b where b.id = r.target_id)
        when 'business_item' then (select i.name || ' · ₹' || i.price || coalesce(' — ' || i.description, '') from public.business_items i where i.id = r.target_id)
        when 'offer' then (select f.title || coalesce(' — ' || f.details, '') from public.offers f where f.id = r.target_id)
      end as t_preview
    from public.reports r
    where include_closed or r.status = 'open'
  )
  select t.id, t.target_type, t.target_id, t.reason, t.status, t.created_at,
         rp.full_name, t.t_author, ap.full_name, coalesce(ap.suspended, false),
         left(t.t_preview, 500), t.t_author is not null,
         (select count(*)::int from public.reports x where x.target_id = t.target_id and x.status = 'open')
  from t
  left join public.profiles rp on rp.id = t.reporter_id
  left join public.profiles ap on ap.id = t.t_author
  order by (t.status = 'open') desc, t.created_at desc
  limit 200;
end $$;

create or replace function public.resolve_report(report_id uuid, action text)
returns void language plpgsql security definer set search_path = '' as $$
declare r public.reports;
begin
  if not private.is_staff() then raise exception 'Moderators only'; end if;
  select * into r from public.reports where id = report_id;
  if r.id is null then raise exception 'Report not found'; end if;
  if action = 'dismiss' then
    update public.reports set status = 'dismissed' where id = report_id;
  elsif action = 'remove' then
    case r.target_type
      when 'post' then delete from public.posts where id = r.target_id;
      when 'comment' then delete from public.comments where id = r.target_id;
      when 'announcement' then delete from public.announcements where id = r.target_id;
      when 'directory' then delete from public.directory_entries where id = r.target_id;
      when 'message' then delete from public.messages where id = r.target_id;
      when 'business' then delete from public.businesses where id = r.target_id;
      when 'business_item' then delete from public.business_items where id = r.target_id;
      when 'offer' then delete from public.offers where id = r.target_id;
      else raise exception 'Profiles cannot be removed here. Suspend the account instead.';
    end case;
    update public.reports set status = 'reviewed' where target_id = r.target_id and status = 'open';
  elsif action = 'reviewed' then
    update public.reports set status = 'reviewed' where target_id = r.target_id and status = 'open';
  else
    raise exception 'Unknown action';
  end if;
end $$;

-- ------------------------------------------------------------------ realtime (orders only: live status)
do $$
begin
  if not exists (select 1 from pg_publication_tables where pubname = 'supabase_realtime' and tablename = 'orders') then
    alter publication supabase_realtime add table public.orders;
  end if;
end $$;
