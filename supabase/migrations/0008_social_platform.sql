-- 0008 Social platform: usernames, privacy, follows, saves, comment replies + likes,
-- activity, people search, official news, rate limits, account deletion.
-- Preserves all existing rows. Existing users are asked to pick a username on next launch.

create extension if not exists pg_trgm with schema extensions;

-- ------------------------------------------------------------------ profiles: identity + privacy

alter table public.profiles
  add column if not exists username text,
  add column if not exists username_changed_at timestamptz,
  add column if not exists cover_url text,
  add column if not exists is_private boolean not null default false,
  add column if not exists show_last_seen boolean not null default true,
  add column if not exists allow_messages text not null default 'everyone';

alter table public.profiles drop constraint if exists profiles_allow_messages_check;
alter table public.profiles add constraint profiles_allow_messages_check check (allow_messages in ('everyone', 'following'));
alter table public.profiles drop constraint if exists profiles_username_format;
alter table public.profiles add constraint profiles_username_format check (
  username is null or (username ~ '^[a-z0-9][a-z0-9._]{1,18}[a-z0-9]$' and username !~ '[._]{2}')
);
alter table public.profiles drop constraint if exists profiles_bio_length;
alter table public.profiles add constraint profiles_bio_length check (bio is null or char_length(bio) <= 300);

create unique index if not exists profiles_username_key on public.profiles (username);
create index if not exists profiles_username_trgm on public.profiles using gin (username extensions.gin_trgm_ops);
create index if not exists profiles_full_name_trgm on public.profiles using gin (full_name extensions.gin_trgm_ops);

-- Names someone just gave up stay theirs for 14 days, so nobody can grab them to impersonate.
create table if not exists private.released_usernames (
  username text primary key,
  user_id uuid not null,
  released_at timestamptz not null default now()
);

create or replace function private.username_problem(name text, uid uuid)
returns text language plpgsql stable security definer set search_path = '' as $$
begin
  if name is null or name !~ '^[a-z0-9][a-z0-9._]{1,18}[a-z0-9]$' or name ~ '[._]{2}' then
    return 'Use 3–20 lowercase letters, numbers, dots or underscores. Start and end with a letter or number.';
  end if;
  if name = any (array['admin','administrator','mod','moderator','moderators','minicoy','maliku','minicoyconnect',
      'malikuconnect','support','help','official','staff','system','root','null','undefined','settings','about',
      'news','team','security','lakshadweep','everyone','here','me','you','account','profile','login','signup'])
     or name like 'official%' or name like 'minicoy_%' or name like 'maliku_%' then
    return 'That username is reserved.';
  end if;
  if exists (select 1 from public.profiles where username = name and id <> uid) then
    return 'That username is taken.';
  end if;
  if exists (select 1 from private.released_usernames r
             where r.username = name and r.user_id <> uid and r.released_at > now() - interval '14 days') then
    return 'That username was used recently. Try another.';
  end if;
  return null;
end $$;

create or replace function private.guard_username()
returns trigger language plpgsql security definer set search_path = '' as $$
declare prob text;
begin
  if new.username is not null then
    new.username := lower(btrim(new.username, ' @'));
  end if;
  if tg_op = 'UPDATE' and new.username is not distinct from old.username then
    return new;
  end if;
  if new.username is null then
    if tg_op = 'UPDATE' and (select auth.uid()) is not null then
      raise exception 'You can''t remove your username.' using errcode = 'P0001';
    end if;
    return new;
  end if;
  prob := private.username_problem(new.username, new.id);
  if prob is not null then raise exception '%', prob using errcode = 'P0001'; end if;
  if tg_op = 'UPDATE' and old.username is not null then
    -- First pick is free; after that, one change every 30 days (admins can override from SQL).
    if (select auth.uid()) is not null and old.username_changed_at is not null
       and old.username_changed_at > now() - interval '30 days' then
      raise exception 'You can change your username again on %.',
        to_char(old.username_changed_at + interval '30 days', 'FMDD Mon YYYY') using errcode = 'P0001';
    end if;
    insert into private.released_usernames (username, user_id, released_at)
    values (old.username, old.id, now())
    on conflict (username) do update set user_id = excluded.user_id, released_at = excluded.released_at;
    new.username_changed_at := now();
  end if;
  return new;
end $$;

drop trigger if exists guard_username on public.profiles;
create trigger guard_username before insert or update of username on public.profiles
  for each row execute function private.guard_username();

-- Turning "last seen" off clears it; switching to public lets pending followers in.
create or replace function private.profile_privacy_changed()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if not new.show_last_seen then new.last_seen_at := null; end if;
  if old.is_private and not new.is_private then
    update public.follows set status = 'accepted' where followee_id = new.id and status = 'pending';
  end if;
  return new;
end $$;

-- Ask before signing up (anon) and while editing.
create or replace function public.username_available(name text)
returns text language sql stable security definer set search_path = '' as $$
  select private.username_problem(lower(btrim(coalesce(name, ''), ' @')),
                                  coalesce((select auth.uid()), '00000000-0000-0000-0000-000000000000'::uuid));
$$;

-- New accounts may bring a username chosen on the sign-up form. If it was taken meanwhile,
-- the account is still created and the app asks for another one.
create or replace function private.handle_new_user()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  begin
    insert into public.profiles (id, full_name, username)
    values (new.id, coalesce(left(new.raw_user_meta_data ->> 'full_name', 80), ''),
            nullif(lower(btrim(coalesce(new.raw_user_meta_data ->> 'username', ''), ' @')), ''));
  exception when others then
    insert into public.profiles (id, full_name)
    values (new.id, coalesce(left(new.raw_user_meta_data ->> 'full_name', 80), ''));
  end;
  return new;
end $$;

-- Role, suspension and privacy settings are private: other users can only read public columns.
revoke select on public.profiles from anon, authenticated;
grant select (id, full_name, username, village, bio, avatar_url, cover_url, created_at, last_seen_at, is_private)
  on public.profiles to authenticated;

create or replace function public.my_profile()
returns setof public.profiles language sql stable security definer set search_path = '' as $$
  select * from public.profiles where id = (select auth.uid());
$$;

-- Staff screens need role and suspension of others.
create or replace function public.staff_people(q text default '')
returns table (id uuid, full_name text, username text, avatar_url text, village text, role text, suspended boolean)
language plpgsql stable security definer set search_path = '' as $$
begin
  if not private.is_staff() then raise exception 'Staff only'; end if;
  return query
  select p.id, p.full_name, p.username, p.avatar_url, p.village, p.role, p.suspended
  from public.profiles p
  where (coalesce(btrim(q), '') = '' and p.role in ('moderator', 'admin'))
     or (coalesce(btrim(q), '') <> '' and (p.full_name ilike '%' || btrim(q, ' @') || '%' or p.username ilike btrim(q, ' @') || '%'))
  order by p.full_name
  limit 50;
end $$;

-- ------------------------------------------------------------------ follows

create table if not exists public.follows (
  follower_id uuid not null references public.profiles (id) on delete cascade,
  followee_id uuid not null references public.profiles (id) on delete cascade,
  status text not null default 'accepted' check (status in ('accepted', 'pending')),
  created_at timestamptz not null default now(),
  primary key (follower_id, followee_id),
  check (follower_id <> followee_id)
);
create index if not exists follows_followee_idx on public.follows (followee_id, status);
alter table public.follows enable row level security;

drop trigger if exists profile_privacy_changed on public.profiles;
create trigger profile_privacy_changed before update of is_private, show_last_seen on public.profiles
  for each row execute function private.profile_privacy_changed();

-- Can I see this person's posts and lists? Yes if public, me, an accepted follower, or staff.
create or replace function private.can_view(target uuid)
returns boolean language sql stable security definer set search_path = '' as $$
  select target = (select auth.uid())
      or not coalesce((select p.is_private from public.profiles p where p.id = target), false)
      or exists (select 1 from public.follows f
                 where f.follower_id = (select auth.uid()) and f.followee_id = target and f.status = 'accepted')
      or private.is_staff();
$$;

create or replace function private.blocked_me(other uuid)
returns boolean language sql stable security definer set search_path = '' as $$
  select exists (select 1 from public.blocks where blocker_id = other and blocked_id = (select auth.uid()));
$$;

drop policy if exists "follows visible" on public.follows;
create policy "follows visible" on public.follows for select to authenticated using (
  follower_id = (select auth.uid()) or followee_id = (select auth.uid())
  or (status = 'accepted' and private.can_view(follower_id) and private.can_view(followee_id))
);

create or replace function public.follow_user(target uuid)
returns text language plpgsql security definer set search_path = '' as $$
declare me uuid := (select auth.uid()); st text; n int;
begin
  if me is null then raise exception 'Not signed in'; end if;
  if target = me then raise exception 'You can''t follow yourself.'; end if;
  if not exists (select 1 from public.profiles where id = target) then raise exception 'User not found'; end if;
  if exists (select 1 from public.blocks where (blocker_id = me and blocked_id = target) or (blocker_id = target and blocked_id = me)) then
    raise exception 'Not available';
  end if;
  if not private.is_active() then raise exception 'Your account is suspended'; end if;
  select status into st from public.follows where follower_id = me and followee_id = target;
  if st is not null then return st; end if;
  select count(*) into n from public.follows where follower_id = me and created_at > now() - interval '1 hour';
  if n >= 100 then raise exception 'You''re following a lot of people quickly. Please wait a while.'; end if;
  st := case when (select is_private from public.profiles where id = target) then 'pending' else 'accepted' end;
  insert into public.follows (follower_id, followee_id, status) values (me, target, st);
  return st;
end $$;

-- Unfollow, or cancel a request.
create or replace function public.unfollow_user(target uuid)
returns void language sql security definer set search_path = '' as $$
  delete from public.follows where follower_id = (select auth.uid()) and followee_id = target;
$$;

create or replace function public.respond_follow(follower uuid, accept boolean)
returns void language plpgsql security definer set search_path = '' as $$
begin
  if accept then
    update public.follows set status = 'accepted', created_at = now()
    where followee_id = (select auth.uid()) and follower_id = follower and status = 'pending';
  else
    delete from public.follows where followee_id = (select auth.uid()) and follower_id = follower and status = 'pending';
  end if;
end $$;

create or replace function public.remove_follower(follower uuid)
returns void language sql security definer set search_path = '' as $$
  delete from public.follows where followee_id = (select auth.uid()) and follower_id = follower;
$$;

-- Blocking someone ends follows both ways.
create or replace function private.block_ends_follows()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  delete from public.follows
  where (follower_id = new.blocker_id and followee_id = new.blocked_id)
     or (follower_id = new.blocked_id and followee_id = new.blocker_id);
  return new;
end $$;
drop trigger if exists block_ends_follows on public.blocks;
create trigger block_ends_follows after insert on public.blocks for each row execute function private.block_ends_follows();

create or replace function public.follow_list(target uuid, which text)
returns table (id uuid, full_name text, username text, avatar_url text, village text, my_status text)
language plpgsql stable security definer set search_path = '' as $$
declare me uuid := (select auth.uid());
begin
  if not private.can_view(target) or private.blocked_me(target) then return; end if;
  return query
  select p.id, p.full_name, p.username, p.avatar_url, p.village,
         (select f2.status from public.follows f2 where f2.follower_id = me and f2.followee_id = p.id)
  from public.follows f
  join public.profiles p on p.id = case when which = 'followers' then f.follower_id else f.followee_id end
  where f.status = 'accepted'
    and (case when which = 'followers' then f.followee_id else f.follower_id end) = target
    and not exists (select 1 from public.blocks b where (b.blocker_id = me and b.blocked_id = p.id) or (b.blocker_id = p.id and b.blocked_id = me))
  order by f.created_at desc
  limit 500;
end $$;

create or replace function public.follow_requests()
returns table (id uuid, full_name text, username text, avatar_url text, village text, requested_at timestamptz)
language sql stable security definer set search_path = '' as $$
  select p.id, p.full_name, p.username, p.avatar_url, p.village, f.created_at
  from public.follows f join public.profiles p on p.id = f.follower_id
  where f.followee_id = (select auth.uid()) and f.status = 'pending'
  order by f.created_at desc;
$$;

-- ------------------------------------------------------------------ posts: privacy-aware reading

drop policy if exists "posts readable by members" on public.posts;
create policy "posts readable by members" on public.posts for select to authenticated
  using (private.can_view(author_id));

drop policy if exists "likes readable by members" on public.post_likes;
create policy "likes readable by members" on public.post_likes for select to authenticated
  using (exists (select 1 from public.posts p where p.id = post_id));
drop policy if exists "like as self" on public.post_likes;
create policy "like as self" on public.post_likes for insert to authenticated
  with check (user_id = (select auth.uid()) and exists (select 1 from public.posts p where p.id = post_id));

drop policy if exists "comments readable by members" on public.comments;
create policy "comments readable by members" on public.comments for select to authenticated
  using (not (select private.i_blocked(comments.author_id)) and exists (select 1 from public.posts p where p.id = post_id));
drop policy if exists "comment as self" on public.comments;
create policy "comment as self" on public.comments for insert to authenticated
  with check (author_id = (select auth.uid()) and (select private.is_active())
              and exists (select 1 from public.posts p where p.id = post_id));

-- Saved posts (private to each person).
create table if not exists public.post_saves (
  user_id uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  post_id uuid not null references public.posts (id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (user_id, post_id)
);
create index if not exists post_saves_user_idx on public.post_saves (user_id, created_at desc);
alter table public.post_saves enable row level security;
drop policy if exists "own saves" on public.post_saves;
create policy "own saves" on public.post_saves for select to authenticated using (user_id = (select auth.uid()));
drop policy if exists "save as self" on public.post_saves;
create policy "save as self" on public.post_saves for insert to authenticated
  with check (user_id = (select auth.uid()) and exists (select 1 from public.posts p where p.id = post_id));
drop policy if exists "unsave own" on public.post_saves;
create policy "unsave own" on public.post_saves for delete to authenticated using (user_id = (select auth.uid()));

-- ------------------------------------------------------------------ comments: replies + likes

alter table public.comments add column if not exists parent_id uuid references public.comments (id) on delete cascade;
create index if not exists comments_post_idx on public.comments (post_id, created_at);
create index if not exists comments_parent_idx on public.comments (parent_id);
alter table public.comments drop constraint if exists comments_body_length;
alter table public.comments add constraint comments_body_length check (char_length(btrim(body)) between 1 and 1000) not valid;

-- Replies stay one level deep (a reply to a reply attaches to the same thread) and on the same post.
create or replace function private.guard_comment_parent()
returns trigger language plpgsql security definer set search_path = '' as $$
declare ppost uuid; pparent uuid;
begin
  if new.parent_id is null then return new; end if;
  select post_id, parent_id into ppost, pparent from public.comments where id = new.parent_id;
  if ppost is null or ppost <> new.post_id then raise exception 'Reply must be on the same post'; end if;
  if pparent is not null then new.parent_id := pparent; end if;
  return new;
end $$;
drop trigger if exists guard_comment_parent on public.comments;
create trigger guard_comment_parent before insert on public.comments for each row execute function private.guard_comment_parent();

create table if not exists public.comment_likes (
  comment_id uuid not null references public.comments (id) on delete cascade,
  user_id uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (comment_id, user_id)
);
create index if not exists comment_likes_user_idx on public.comment_likes (user_id);
alter table public.comment_likes enable row level security;
drop policy if exists "comment likes visible" on public.comment_likes;
create policy "comment likes visible" on public.comment_likes for select to authenticated
  using (exists (select 1 from public.comments c where c.id = comment_id));
drop policy if exists "like comment as self" on public.comment_likes;
create policy "like comment as self" on public.comment_likes for insert to authenticated
  with check (user_id = (select auth.uid()) and exists (select 1 from public.comments c where c.id = comment_id));
drop policy if exists "unlike own comment like" on public.comment_likes;
create policy "unlike own comment like" on public.comment_likes for delete to authenticated using (user_id = (select auth.uid()));

create or replace view public.comments_feed with (security_invoker = true) as
select c.id, c.post_id, c.author_id, c.body, c.created_at, c.parent_id,
       pr.full_name as author_name, pr.username as author_username, pr.avatar_url as author_avatar,
       (select count(*) from public.comment_likes l where l.comment_id = c.id) as like_count,
       exists (select 1 from public.comment_likes l where l.comment_id = c.id and l.user_id = (select auth.uid())) as liked_by_me
from public.comments c
join public.profiles pr on pr.id = c.author_id;
grant select on public.comments_feed to authenticated;

-- ------------------------------------------------------------------ feed view (adds username + saved)

create or replace view public.posts_feed with (security_invoker = true) as
select p.id, p.author_id, p.body, p.image_url, p.village, p.created_at,
       pr.full_name as author_name, pr.avatar_url as author_avatar, pr.village as author_village,
       (select count(*) from public.post_likes l where l.post_id = p.id) as like_count,
       (select count(*) from public.comments c where c.post_id = p.id) as comment_count,
       exists (select 1 from public.post_likes l where l.post_id = p.id and l.user_id = (select auth.uid())) as liked_by_me,
       pr.username as author_username,
       exists (select 1 from public.post_saves s where s.post_id = p.id and s.user_id = (select auth.uid())) as saved_by_me
from public.posts p
join public.profiles pr on pr.id = p.author_id
where not exists (select 1 from public.blocks b where b.blocker_id = (select auth.uid()) and b.blocked_id = p.author_id)
  and not private.blocked_me(p.author_id);

create index if not exists posts_author_idx on public.posts (author_id, created_at desc);
create index if not exists posts_created_idx on public.posts (created_at desc, id);
create index if not exists post_likes_user_idx on public.post_likes (user_id);

-- ------------------------------------------------------------------ profiles: card, search, activity

create or replace function public.profile_card(target uuid)
returns table (
  id uuid, full_name text, username text, village text, bio text, avatar_url text, cover_url text,
  is_private boolean, created_at timestamptz, last_seen_at timestamptz, allow_messages text,
  posts_count bigint, followers_count bigint, following_count bigint,
  my_status text, follows_me boolean, can_view boolean, i_blocked boolean
) language plpgsql stable security definer set search_path = '' as $$
declare me uuid := (select auth.uid());
begin
  if me is null or private.blocked_me(target) then return; end if;
  return query
  select p.id, p.full_name, p.username, p.village, p.bio, p.avatar_url, p.cover_url,
         p.is_private, p.created_at, p.last_seen_at, p.allow_messages,
         (select count(*) from public.posts x where x.author_id = p.id),
         (select count(*) from public.follows f where f.followee_id = p.id and f.status = 'accepted'),
         (select count(*) from public.follows f where f.follower_id = p.id and f.status = 'accepted'),
         (select f.status from public.follows f where f.follower_id = me and f.followee_id = p.id),
         exists (select 1 from public.follows f where f.follower_id = p.id and f.followee_id = me and f.status = 'accepted'),
         private.can_view(p.id),
         exists (select 1 from public.blocks b where b.blocker_id = me and b.blocked_id = p.id)
  from public.profiles p where p.id = target;
end $$;

create or replace function public.profile_by_username(handle text)
returns uuid language sql stable security definer set search_path = '' as $$
  select id from public.profiles where username = lower(btrim(handle, ' @'));
$$;

create or replace function public.search_people(q text, max_items int default 30)
returns table (id uuid, full_name text, username text, avatar_url text, village text, is_private boolean, my_status text)
language plpgsql stable security definer set search_path = '' as $$
declare me uuid := (select auth.uid());
        term text := replace(replace(replace(lower(btrim(coalesce(q, ''), ' @')), '\', ''), '%', ''), '_', '\_');
begin
  if me is null or length(term) = 0 then return; end if;
  return query
  select p.id, p.full_name, p.username, p.avatar_url, p.village, p.is_private,
         (select f.status from public.follows f where f.follower_id = me and f.followee_id = p.id)
  from public.profiles p
  where p.id <> me and p.full_name <> ''
    and (p.username like term || '%' or p.full_name ilike '%' || term || '%' or p.username like '%' || term || '%')
    and not exists (select 1 from public.blocks b where (b.blocker_id = me and b.blocked_id = p.id) or (b.blocker_id = p.id and b.blocked_id = me))
  order by (p.username = term) desc, (p.username like term || '%') desc, (p.full_name ilike term || '%') desc, p.full_name
  limit least(greatest(max_items, 1), 50);
end $$;

-- Likes, comments, replies and follows on my things, newest first.
create or replace function public.my_activity(max_items int default 80)
returns table (kind text, actor_id uuid, actor_name text, actor_username text, actor_avatar text,
               post_id uuid, comment_id uuid, snippet text, post_image text, created_at timestamptz)
language sql stable security definer set search_path = '' as $$
  with me as (select (select auth.uid()) as id),
  items as (
    select 'like'::text as kind, l.user_id as actor, p.id as post_id, null::uuid as comment_id,
           left(p.body, 90) as snippet, p.image_url as post_image, l.created_at
    from public.post_likes l join public.posts p on p.id = l.post_id
    where p.author_id = (select id from me) and l.user_id <> (select id from me)
    union all
    select 'comment', c.author_id, c.post_id, c.id, left(c.body, 90), p.image_url, c.created_at
    from public.comments c join public.posts p on p.id = c.post_id
    left join public.comments par on par.id = c.parent_id
    where p.author_id = (select id from me) and c.author_id <> (select id from me)
      and (par.id is null or par.author_id <> (select id from me))
    union all
    select 'reply', c.author_id, c.post_id, c.id, left(c.body, 90), p.image_url, c.created_at
    from public.comments c join public.comments par on par.id = c.parent_id join public.posts p on p.id = c.post_id
    where par.author_id = (select id from me) and c.author_id <> (select id from me)
    union all
    select 'comment_like', cl.user_id, c.post_id, c.id, left(c.body, 90), p.image_url, cl.created_at
    from public.comment_likes cl join public.comments c on c.id = cl.comment_id join public.posts p on p.id = c.post_id
    where c.author_id = (select id from me) and cl.user_id <> (select id from me)
    union all
    select case when f.status = 'pending' then 'follow_request' else 'follow' end, f.follower_id, null, null, null, null, f.created_at
    from public.follows f where f.followee_id = (select id from me)
  )
  select i.kind, a.id, a.full_name, a.username, a.avatar_url, i.post_id, i.comment_id, i.snippet, i.post_image, i.created_at
  from items i join public.profiles a on a.id = i.actor
  where i.created_at > now() - interval '60 days'
    and not exists (select 1 from public.blocks b where b.blocker_id = (select id from me) and b.blocked_id = a.id)
  order by i.created_at desc
  limit least(greatest(max_items, 1), 200);
$$;

-- ------------------------------------------------------------------ news: official vs community

alter table public.announcements add column if not exists official boolean not null default false;
update public.announcements a set official = true
  where exists (select 1 from public.profiles p where p.id = a.author_id and p.role in ('moderator', 'admin'))
    and not a.official;

create or replace function private.set_announcement_official()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if tg_op = 'INSERT' then
    new.official := (select auth.uid()) is null and new.official or private.is_staff();
  else
    new.official := old.official;
  end if;
  return new;
end $$;
drop trigger if exists set_announcement_official on public.announcements;
create trigger set_announcement_official before insert or update on public.announcements
  for each row execute function private.set_announcement_official();

-- ------------------------------------------------------------------ chats: privacy + safer account deletion

create or replace function public.start_direct_chat(other_user uuid)
returns uuid language plpgsql security definer set search_path = '' as $$
declare
  me uuid := (select auth.uid());
  conv uuid;
begin
  if me is null then raise exception 'Not signed in'; end if;
  if other_user = me then raise exception 'Cannot chat with yourself'; end if;
  if not exists (select 1 from public.profiles where id = other_user) then raise exception 'User not found'; end if;
  if exists (select 1 from public.blocks
             where (blocker_id = me and blocked_id = other_user)
                or (blocker_id = other_user and blocked_id = me)) then
    raise exception 'Chat not available';
  end if;
  select c.id into conv
  from public.conversations c
  join public.conversation_members a on a.conversation_id = c.id and a.user_id = me
  join public.conversation_members b on b.conversation_id = c.id and b.user_id = other_user
  where not c.is_group
  limit 1;
  if conv is null then
    if not private.is_active() then raise exception 'Your account is suspended'; end if;
    if (select allow_messages from public.profiles where id = other_user) = 'following'
       and not exists (select 1 from public.follows where follower_id = other_user and followee_id = me and status = 'accepted')
       and not private.is_staff() then
      raise exception 'This person only accepts messages from people they follow.';
    end if;
    insert into public.conversations (is_group, created_by) values (false, me) returning id into conv;
    insert into public.conversation_members (conversation_id, user_id) values (conv, me), (conv, other_user);
  else
    update public.chat_settings set hidden = false where user_id = me and conversation_id = conv;
  end if;
  return conv;
end $$;

create or replace function public.touch_last_seen()
returns void language sql security definer set search_path = '' as $$
  update public.profiles set last_seen_at = case when show_last_seen then now() else null end
  where id = (select auth.uid());
$$;

-- A group must not vanish for everyone when the person who created it deletes their account.
alter table public.conversations alter column created_by drop not null;
alter table public.conversations drop constraint if exists conversations_created_by_fkey;
alter table public.conversations add constraint conversations_created_by_fkey
  foreign key (created_by) references public.profiles (id) on delete set null;

-- ------------------------------------------------------------------ covers: storage cleanup

create or replace function private.cleanup_avatar()
returns trigger language plpgsql security definer set search_path = '' as $$
declare p text := private.public_object_path(old.avatar_url, 'avatars');
        c text := private.public_object_path(old.cover_url, 'avatars');
begin
  if p is not null and (tg_op = 'DELETE' or new.avatar_url is distinct from old.avatar_url) then
    perform private.queue_file('avatars', p);
  end if;
  if c is not null and (tg_op = 'DELETE' or new.cover_url is distinct from old.cover_url) then
    perform private.queue_file('avatars', c);
  end if;
  return null;
end $$;
drop trigger if exists cleanup_avatar on public.profiles;
create trigger cleanup_avatar after delete or update of avatar_url, cover_url on public.profiles
  for each row execute function private.cleanup_avatar();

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
      )
    limit 500
  )
  insert into private.storage_cleanup (bucket, path)
  select bucket_id, name from orphans
  on conflict (bucket, path) do nothing;
  get diagnostics n = row_count;
  return n;
end $$;

-- ------------------------------------------------------------------ abuse: rate limits

create or replace function private.rate_limit()
returns trigger language plpgsql security definer set search_path = '' as $$
declare n int; who uuid := (select auth.uid());
begin
  if who is null or private.is_staff() then return new; end if;
  execute format('select count(*) from %I.%I where %I = $1 and created_at > now() - interval ''1 hour''',
                 tg_table_schema, tg_table_name, tg_argv[0]) into n using who;
  if n >= tg_argv[1]::int then
    raise exception 'You''re doing that very often. Please wait a little and try again.' using errcode = 'P0001';
  end if;
  return new;
end $$;

drop trigger if exists rate_limit on public.posts;
create trigger rate_limit before insert on public.posts for each row execute function private.rate_limit('author_id', '15');
drop trigger if exists rate_limit on public.comments;
create trigger rate_limit before insert on public.comments for each row execute function private.rate_limit('author_id', '60');
drop trigger if exists rate_limit on public.reports;
create trigger rate_limit before insert on public.reports for each row execute function private.rate_limit('reporter_id', '20');
drop trigger if exists rate_limit on public.messages;
create trigger rate_limit before insert on public.messages for each row execute function private.rate_limit('sender_id', '300');
drop trigger if exists rate_limit on public.directory_entries;
create trigger rate_limit before insert on public.directory_entries for each row execute function private.rate_limit('owner_id', '10');

-- ------------------------------------------------------------------ delete my account

create or replace function public.delete_my_account(confirm text)
returns void language plpgsql security definer set search_path = '' as $$
declare me uuid := (select auth.uid()); handle text;
begin
  if me is null then raise exception 'Not signed in'; end if;
  select username into handle from public.profiles where id = me;
  if lower(btrim(coalesce(confirm, ''), ' @')) <> coalesce(handle, 'delete') then
    raise exception 'Type your username exactly to confirm.';
  end if;
  -- Cascades remove the profile, posts, comments, likes, saves, follows, listings, messages and
  -- memberships; the cleanup triggers queue their files for deletion from storage.
  delete from auth.users where id = me;
end $$;

-- ------------------------------------------------------------------ grants + realtime

revoke execute on function public.username_available(text) from public;
grant execute on function public.username_available(text) to anon, authenticated;
do $$
declare f text;
begin
  foreach f in array array[
    'public.my_profile()', 'public.staff_people(text)', 'public.follow_user(uuid)', 'public.unfollow_user(uuid)',
    'public.respond_follow(uuid, boolean)', 'public.remove_follower(uuid)', 'public.follow_list(uuid, text)',
    'public.follow_requests()', 'public.profile_card(uuid)', 'public.profile_by_username(text)',
    'public.search_people(text, integer)', 'public.my_activity(integer)', 'public.delete_my_account(text)',
    'public.start_direct_chat(uuid)', 'public.touch_last_seen()']
  loop
    execute format('revoke execute on function %s from public, anon', f);
    execute format('grant execute on function %s to authenticated', f);
  end loop;
end $$;

do $$
begin
  if not exists (select 1 from pg_publication_tables where pubname = 'supabase_realtime' and tablename = 'post_likes') then
    alter publication supabase_realtime add table public.post_likes;
  end if;
  if not exists (select 1 from pg_publication_tables where pubname = 'supabase_realtime' and tablename = 'comments') then
    alter publication supabase_realtime add table public.comments;
  end if;
  if not exists (select 1 from pg_publication_tables where pubname = 'supabase_realtime' and tablename = 'follows') then
    alter publication supabase_realtime add table public.follows;
  end if;
end $$;
