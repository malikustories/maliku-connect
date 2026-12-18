-- Minicoy Connect Phase 2B: ship updates read from the public LakShip Telegram channel,
-- polls (2–4 options, one vote each) and an opt-in blood donor list.

-- ------------------------------------------------------------------ ships (LakShip, unofficial)
create table if not exists public.ship_updates (
  id               bigint primary key,            -- post number in t.me/lakport
  posted_at        timestamptz not null,
  body             text not null default '',
  doc_title        text,
  is_schedule      boolean not null default false, -- a schedule PDF posted as a file
  mentions_minicoy boolean not null default false,
  fetched_at       timestamptz not null default now()
);
create index if not exists ship_updates_posted_idx on public.ship_updates (posted_at desc);
alter table public.ship_updates enable row level security;
drop policy if exists "ship updates readable" on public.ship_updates;
create policy "ship updates readable" on public.ship_updates for select to authenticated using (true);
-- Written only by the lakship-sync Edge Function (service role).
revoke insert, update, delete on public.ship_updates from anon, authenticated;

create or replace function private.run_lakship_sync()
returns void language plpgsql security definer set search_path = '' as $$
begin
  perform net.http_post(
    url := 'https://vbupaojaacznzjttcurn.supabase.co/functions/v1/lakship-sync',
    headers := jsonb_build_object(
      'Content-Type', 'application/json',
      'x-cleanup-token', (select decrypted_secret from vault.decrypted_secrets where name = 'storage_cleanup_token')),
    body := '{}'::jsonb,
    timeout_milliseconds := 45000
  );
end $$;

select cron.unschedule(jobid) from cron.job where jobname = 'lakship-sync';
select cron.schedule('lakship-sync', '*/10 * * * *', $cron$select private.run_lakship_sync()$cron$);

-- ------------------------------------------------------------------ polls
create table if not exists public.polls (
  id          uuid primary key default gen_random_uuid(),
  author_id   uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  question    text not null check (char_length(btrim(question)) between 5 and 200),
  options     text[] not null check (cardinality(options) between 2 and 4),
  village     text check (village is null or char_length(village) <= 40),
  ends_at     timestamptz not null,
  created_at  timestamptz not null default now(),
  check (ends_at > created_at and ends_at <= created_at + interval '30 days')
);
create index if not exists polls_created_idx on public.polls (created_at desc);

create or replace function private.guard_poll()
returns trigger language plpgsql security definer set search_path = '' as $$
declare o text;
begin
  foreach o in array new.options loop
    if o is null or char_length(btrim(o)) not between 1 and 80 then
      raise exception 'Each option needs 1 to 80 characters.';
    end if;
  end loop;
  if (select count(distinct lower(btrim(x))) from unnest(new.options) x) <> cardinality(new.options) then
    raise exception 'Options must be different from each other.';
  end if;
  return new;
end $$;
drop trigger if exists guard_poll on public.polls;
create trigger guard_poll before insert on public.polls for each row execute function private.guard_poll();
drop trigger if exists rate_limit on public.polls;
create trigger rate_limit before insert on public.polls for each row execute function private.rate_limit('author_id', '5');

alter table public.polls enable row level security;
drop policy if exists "polls readable" on public.polls;
create policy "polls readable" on public.polls for select to authenticated using (not private.blocked_me(author_id));
drop policy if exists "create own poll" on public.polls;
create policy "create own poll" on public.polls for insert to authenticated
  with check (author_id = (select auth.uid()) and (select private.is_active()));
drop policy if exists "delete own poll or staff" on public.polls;
create policy "delete own poll or staff" on public.polls for delete to authenticated
  using (author_id = (select auth.uid()) or (select private.is_staff()));

create table if not exists public.poll_votes (
  poll_id     uuid not null references public.polls (id) on delete cascade,
  user_id     uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  option_idx  smallint not null check (option_idx between 0 and 3),
  created_at  timestamptz not null default now(),
  primary key (poll_id, user_id)
);

create or replace function private.guard_vote()
returns trigger language plpgsql security definer set search_path = '' as $$
declare p public.polls;
begin
  select * into p from public.polls where id = new.poll_id;
  if p.id is null then raise exception 'This poll is gone.'; end if;
  if p.ends_at <= now() then raise exception 'This poll has ended.'; end if;
  if new.option_idx >= cardinality(p.options) then raise exception 'Pick one of the options.'; end if;
  return new;
end $$;
drop trigger if exists guard_vote on public.poll_votes;
create trigger guard_vote before insert on public.poll_votes for each row execute function private.guard_vote();

alter table public.poll_votes enable row level security;
-- Votes are secret: each person sees only their own; totals come from poll_feed().
drop policy if exists "see own vote" on public.poll_votes;
create policy "see own vote" on public.poll_votes for select to authenticated using (user_id = (select auth.uid()));
drop policy if exists "vote as self" on public.poll_votes;
create policy "vote as self" on public.poll_votes for insert to authenticated
  with check (user_id = (select auth.uid()) and (select private.is_active())
              and exists (select 1 from public.polls p where p.id = poll_id and not private.blocked_me(p.author_id)));

create or replace function public.poll_feed(max_items int default 50)
returns table (id uuid, author_id uuid, author_name text, author_username text, author_avatar text,
               question text, options text[], village text, ends_at timestamptz, created_at timestamptz,
               counts int[], total int, my_vote smallint)
language sql stable security definer set search_path = '' as $$
  select p.id, p.author_id, a.full_name, a.username, a.avatar_url, p.question, p.options, p.village, p.ends_at, p.created_at,
         array(select (select count(*)::int from public.poll_votes v where v.poll_id = p.id and v.option_idx = i)
               from generate_series(0, cardinality(p.options) - 1) i),
         (select count(*)::int from public.poll_votes v where v.poll_id = p.id),
         (select v.option_idx from public.poll_votes v where v.poll_id = p.id and v.user_id = (select auth.uid()))
  from public.polls p join public.profiles a on a.id = p.author_id
  where (select auth.uid()) is not null and not private.blocked_me(p.author_id) and not private.i_blocked(p.author_id)
  order by (p.ends_at > now()) desc, p.created_at desc
  limit least(greatest(max_items, 1), 100);
$$;
revoke execute on function public.poll_feed(int) from public, anon;
grant execute on function public.poll_feed(int) to authenticated;

-- ------------------------------------------------------------------ blood donors (opt-in)
create table if not exists public.blood_donors (
  user_id       uuid primary key default auth.uid() references public.profiles (id) on delete cascade,
  blood_group   text not null check (blood_group in ('A+', 'A-', 'B+', 'B-', 'AB+', 'AB-', 'O+', 'O-')),
  village       text check (village is null or char_length(village) <= 40),
  phone         text not null check (phone ~ '^\+?[0-9 ]{6,16}$'),
  visible       boolean not null default true,
  last_donated  date,
  note          text check (note is null or char_length(note) <= 200),
  updated_at    timestamptz not null default now()
);
create index if not exists blood_donors_group_idx on public.blood_donors (blood_group) where visible;

alter table public.blood_donors enable row level security;
-- Hidden donors are seen only by themselves.
drop policy if exists "visible donors" on public.blood_donors;
create policy "visible donors" on public.blood_donors for select to authenticated
  using (user_id = (select auth.uid()) or (visible and not private.blocked_me(user_id) and not private.i_blocked(user_id)));
drop policy if exists "join as self" on public.blood_donors;
create policy "join as self" on public.blood_donors for insert to authenticated with check (user_id = (select auth.uid()));
drop policy if exists "edit own donor card" on public.blood_donors;
create policy "edit own donor card" on public.blood_donors for update to authenticated
  using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()));
drop policy if exists "leave donor list" on public.blood_donors;
create policy "leave donor list" on public.blood_donors for delete to authenticated using (user_id = (select auth.uid()));

-- ------------------------------------------------------------------ housekeeping
select cron.unschedule(jobid) from cron.job where jobname = 'island-housekeeping';
select cron.schedule('island-housekeeping', '35 3 * * *', $cron$
  delete from public.ship_updates where posted_at < now() - interval '30 days';
  delete from public.polls where ends_at < now() - interval '90 days';
$cron$);

-- ------------------------------------------------------------------ moderation: polls can be reported
alter table public.reports drop constraint if exists reports_target_type_check;
alter table public.reports add constraint reports_target_type_check
  check (target_type in ('post', 'comment', 'profile', 'message', 'directory', 'announcement', 'business', 'business_item', 'offer', 'poll'));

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
      else raise exception 'Profiles cannot be removed here. Suspend the account instead.';
    end case;
    update public.reports set status = 'reviewed' where target_id = r.target_id and status = 'open';
  elsif action = 'reviewed' then
    update public.reports set status = 'reviewed' where target_id = r.target_id and status = 'open';
  else
    raise exception 'Unknown action';
  end if;
end $$;
