-- Minicoy Connect Phase 2C: one shared listings engine for Buy & sell, Today's catch,
-- Lost & found and Jobs. Same rules, moderation, photo clean-up and limits for all four.

create table if not exists public.classifieds (
  id          uuid primary key default gen_random_uuid(),
  owner_id    uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  kind        text not null check (kind in ('sell', 'catch', 'lost', 'found', 'hiring', 'offering')),
  title       text not null check (char_length(btrim(title)) between 2 and 100),
  details     text check (details is null or char_length(details) <= 1000),
  category    text check (category is null or char_length(category) <= 30),
  price       numeric(12,2) check (price is null or (price >= 0 and price <= 10000000)),
  price_unit  text check (price_unit is null or char_length(price_unit) <= 20),
  quantity    text check (quantity is null or char_length(quantity) <= 40),
  village     text check (village is null or char_length(village) <= 40),
  place       text check (place is null or char_length(place) <= 100),
  phone       text check (phone is null or phone ~ '^\+?[0-9 ]{6,16}$'),
  whatsapp    text check (whatsapp is null or whatsapp ~ '^\+?[0-9 ]{6,16}$'),
  photos      text[] not null default '{}' check (cardinality(photos) <= 4),
  status      text not null default 'open' check (status in ('open', 'sold', 'resolved', 'closed')),
  expires_at  timestamptz not null default now() + interval '30 days',
  created_at  timestamptz not null default now(),
  updated_at  timestamptz not null default now(),
  check (phone is not null or whatsapp is not null)
);
create index if not exists classifieds_kind_idx on public.classifieds (kind, created_at desc);
create index if not exists classifieds_owner_idx on public.classifieds (owner_id, created_at desc);
create index if not exists classifieds_expiry_idx on public.classifieds (expires_at);

-- Categories per kind, expiry set by the server: Today's catch ends at midnight (island time),
-- lost & found runs 60 days, everything else 30. Owner and kind never change after posting.
create or replace function private.guard_classified()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if new.kind = 'sell' and coalesce(new.category, '') not in ('fish', 'boats', 'bikes', 'phones', 'other') then
    raise exception 'Pick a category: fish, boats, bikes, phones or other.';
  end if;
  if new.kind in ('lost', 'found', 'hiring', 'offering', 'catch') then new.category := null; end if;
  if new.kind = 'catch' and new.price is null then raise exception 'Add the price per kg.'; end if;
  if tg_op = 'INSERT' then
    new.status := 'open';
    new.expires_at := case new.kind
      when 'catch' then ((now() at time zone 'Asia/Kolkata')::date + 1)::timestamp at time zone 'Asia/Kolkata'
      when 'lost' then now() + interval '60 days'
      when 'found' then now() + interval '60 days'
      else now() + interval '30 days' end;
  else
    new.owner_id := old.owner_id;
    new.kind := old.kind;
    new.created_at := old.created_at;
    new.updated_at := now();
    -- Owners can't stretch a listing; reopening a closed one doesn't extend it either.
    if new.expires_at > old.expires_at then new.expires_at := old.expires_at; end if;
    if new.status = 'sold' and old.kind <> 'sell' and old.kind <> 'catch' then raise exception 'Only items for sale can be marked sold.'; end if;
    if new.status = 'resolved' and old.kind not in ('lost', 'found') then raise exception 'Only lost and found posts can be resolved.'; end if;
  end if;
  return new;
end $$;
drop trigger if exists guard_classified on public.classifieds;
create trigger guard_classified before insert or update on public.classifieds for each row execute function private.guard_classified();
drop trigger if exists rate_limit on public.classifieds;
create trigger rate_limit before insert on public.classifieds for each row execute function private.rate_limit('owner_id', '20');

alter table public.classifieds enable row level security;
drop policy if exists "classifieds readable" on public.classifieds;
create policy "classifieds readable" on public.classifieds for select to authenticated
  using (owner_id = (select auth.uid()) or (not private.blocked_me(owner_id) and not private.i_blocked(owner_id)));
drop policy if exists "post own classified" on public.classifieds;
create policy "post own classified" on public.classifieds for insert to authenticated
  with check (owner_id = (select auth.uid()) and (select private.is_active()));
drop policy if exists "edit own classified" on public.classifieds;
create policy "edit own classified" on public.classifieds for update to authenticated
  using (owner_id = (select auth.uid()) and (select private.is_active()))
  with check (owner_id = (select auth.uid()));
drop policy if exists "delete own classified or staff" on public.classifieds;
create policy "delete own classified or staff" on public.classifieds for delete to authenticated
  using (owner_id = (select auth.uid()) or (select private.is_staff()));

-- ------------------------------------------------------------------ photos (market bucket)
create or replace function private.cleanup_classified_photos()
returns trigger language plpgsql security definer set search_path = '' as $$
declare u text; p text;
begin
  for u in select unnest(old.photos) except select unnest(case when tg_op = 'DELETE' then '{}'::text[] else new.photos end) loop
    p := private.public_object_path(u, 'market');
    if p is not null then perform private.queue_file('market', p); end if;
  end loop;
  return null;
end $$;
drop trigger if exists cleanup_classified_photos on public.classifieds;
create trigger cleanup_classified_photos after delete or update of photos on public.classifieds
  for each row execute function private.cleanup_classified_photos();

-- The daily orphan sweep must know classifieds photos live in the market bucket too.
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
            and not exists (select 1 from public.offers f where private.public_object_path(f.photo_url, 'market') = o.name)
            and not exists (select 1 from public.classifieds c, unnest(c.photos) ph
                            where private.public_object_path(ph, 'market') = o.name))
      )
    limit 500
  )
  insert into private.storage_cleanup (bucket, path)
  select bucket_id, name from orphans
  on conflict (bucket, path) do nothing;
  get diagnostics n = row_count;
  return n;
end $$;

-- Expired listings stay with their owner for 30 days (to repost or check), then go with their photos.
select cron.unschedule(jobid) from cron.job where jobname = 'classifieds-housekeeping';
select cron.schedule('classifieds-housekeeping', '50 3 * * *', $cron$
  delete from public.classifieds where expires_at < now() - interval '30 days';
$cron$);

-- ------------------------------------------------------------------ moderation
alter table public.reports drop constraint if exists reports_target_type_check;
alter table public.reports add constraint reports_target_type_check
  check (target_type in ('post', 'comment', 'profile', 'message', 'directory', 'announcement', 'business',
                         'business_item', 'offer', 'poll', 'classified'));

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
        when 'poll' then (select pl.author_id from public.polls pl where pl.id = r.target_id)
        when 'classified' then (select c.owner_id from public.classifieds c where c.id = r.target_id)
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
        when 'poll' then (select pl.question || ' — ' || array_to_string(pl.options, ' / ') from public.polls pl where pl.id = r.target_id)
        when 'classified' then (select initcap(c.kind) || ': ' || c.title || coalesce(' — ' || c.details, '') from public.classifieds c where c.id = r.target_id)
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
      when 'poll' then delete from public.polls where id = r.target_id;
      when 'classified' then delete from public.classifieds where id = r.target_id;
      else raise exception 'Profiles cannot be removed here. Suspend the account instead.';
    end case;
    update public.reports set status = 'reviewed' where target_id = r.target_id and status = 'open';
  elsif action = 'reviewed' then
    update public.reports set status = 'reviewed' where target_id = r.target_id and status = 'open';
  else
    raise exception 'Unknown action';
  end if;
end $$;
