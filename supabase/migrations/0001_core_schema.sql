-- Minicoy Connect: core schema (profiles, feed, announcements, directory, chat, safety)
-- Every table has RLS. The app requires login, so anon gets nothing.

create schema if not exists private;
grant usage on schema private to authenticated;

-- ---------------------------------------------------------------- profiles
create table public.profiles (
  id          uuid primary key references auth.users (id) on delete cascade,
  full_name   text not null default '' check (char_length(full_name) <= 80),
  village     text check (char_length(village) <= 40),
  bio         text check (char_length(bio) <= 300),
  avatar_url  text,
  role        text not null default 'member' check (role in ('member', 'moderator', 'admin')),
  created_at  timestamptz not null default now()
);

create or replace function private.is_staff()
returns boolean language sql stable security definer set search_path = '' as $$
  select exists (
    select 1 from public.profiles
    where id = (select auth.uid()) and role in ('moderator', 'admin')
  );
$$;

create or replace function private.is_admin()
returns boolean language sql stable security definer set search_path = '' as $$
  select exists (
    select 1 from public.profiles where id = (select auth.uid()) and role = 'admin'
  );
$$;

-- New auth user -> profile row (name comes from sign-up metadata)
create or replace function private.handle_new_user()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  insert into public.profiles (id, full_name)
  values (new.id, coalesce(left(new.raw_user_meta_data ->> 'full_name', 80), ''));
  return new;
end;
$$;

create trigger on_auth_user_created
  after insert on auth.users
  for each row execute function private.handle_new_user();

-- Members cannot promote themselves. Role changes from the SQL editor (no auth.uid()) are allowed.
create or replace function private.guard_profile_role()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if new.role is distinct from old.role
     and (select auth.uid()) is not null
     and not private.is_admin() then
    raise exception 'Only admins can change roles';
  end if;
  return new;
end;
$$;

create trigger guard_profile_role
  before update on public.profiles
  for each row execute function private.guard_profile_role();

alter table public.profiles enable row level security;
create policy "profiles readable by members" on public.profiles
  for select to authenticated using (true);
create policy "update own profile" on public.profiles
  for update to authenticated
  using (id = (select auth.uid())) with check (id = (select auth.uid()));

-- ---------------------------------------------------------------- feed
create table public.posts (
  id          uuid primary key default gen_random_uuid(),
  author_id   uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  body        text not null check (char_length(body) between 1 and 4000),
  image_url   text,
  village     text check (char_length(village) <= 40),
  created_at  timestamptz not null default now()
);
create index posts_created_at_idx on public.posts (created_at desc);
create index posts_author_idx on public.posts (author_id);

alter table public.posts enable row level security;
create policy "posts readable by members" on public.posts
  for select to authenticated using (true);
create policy "create own posts" on public.posts
  for insert to authenticated with check (author_id = (select auth.uid()));
create policy "edit own posts" on public.posts
  for update to authenticated
  using (author_id = (select auth.uid())) with check (author_id = (select auth.uid()));
create policy "delete own posts or staff" on public.posts
  for delete to authenticated
  using (author_id = (select auth.uid()) or (select private.is_staff()));

create table public.post_likes (
  post_id     uuid not null references public.posts (id) on delete cascade,
  user_id     uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  created_at  timestamptz not null default now(),
  primary key (post_id, user_id)
);
create index post_likes_user_idx on public.post_likes (user_id);

alter table public.post_likes enable row level security;
create policy "likes readable by members" on public.post_likes
  for select to authenticated using (true);
create policy "like as self" on public.post_likes
  for insert to authenticated with check (user_id = (select auth.uid()));
create policy "unlike own" on public.post_likes
  for delete to authenticated using (user_id = (select auth.uid()));

create table public.comments (
  id          uuid primary key default gen_random_uuid(),
  post_id     uuid not null references public.posts (id) on delete cascade,
  author_id   uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  body        text not null check (char_length(body) between 1 and 1000),
  created_at  timestamptz not null default now()
);
create index comments_post_idx on public.comments (post_id, created_at);
create index comments_author_idx on public.comments (author_id);

alter table public.comments enable row level security;
create policy "comments readable by members" on public.comments
  for select to authenticated using (true);
create policy "comment as self" on public.comments
  for insert to authenticated with check (author_id = (select auth.uid()));
create policy "delete own comments or staff" on public.comments
  for delete to authenticated
  using (author_id = (select auth.uid()) or (select private.is_staff()));

-- ---------------------------------------------------------------- safety
create table public.blocks (
  blocker_id  uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  blocked_id  uuid not null references public.profiles (id) on delete cascade,
  created_at  timestamptz not null default now(),
  primary key (blocker_id, blocked_id),
  check (blocker_id <> blocked_id)
);
create index blocks_blocked_idx on public.blocks (blocked_id);

alter table public.blocks enable row level security;
create policy "see own blocks" on public.blocks
  for select to authenticated using (blocker_id = (select auth.uid()));
create policy "block as self" on public.blocks
  for insert to authenticated with check (blocker_id = (select auth.uid()));
create policy "unblock own" on public.blocks
  for delete to authenticated using (blocker_id = (select auth.uid()));

create table public.reports (
  id           uuid primary key default gen_random_uuid(),
  reporter_id  uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  target_type  text not null check (target_type in ('post', 'comment', 'profile', 'message', 'directory')),
  target_id    uuid not null,
  reason       text not null check (char_length(reason) between 1 and 500),
  status       text not null default 'open' check (status in ('open', 'reviewed', 'dismissed')),
  created_at   timestamptz not null default now()
);
create index reports_reporter_idx on public.reports (reporter_id);

alter table public.reports enable row level security;
create policy "file reports as self" on public.reports
  for insert to authenticated with check (reporter_id = (select auth.uid()) and status = 'open');
create policy "see own reports or staff" on public.reports
  for select to authenticated
  using (reporter_id = (select auth.uid()) or (select private.is_staff()));
create policy "staff review reports" on public.reports
  for update to authenticated
  using ((select private.is_staff())) with check ((select private.is_staff()));

-- Feed with author info and counts; hides authors you blocked. Runs with the caller's RLS.
create view public.posts_feed with (security_invoker = true) as
select
  p.id, p.author_id, p.body, p.image_url, p.village, p.created_at,
  pr.full_name  as author_name,
  pr.avatar_url as author_avatar,
  pr.village    as author_village,
  (select count(*) from public.post_likes l where l.post_id = p.id) as like_count,
  (select count(*) from public.comments c where c.post_id = p.id)   as comment_count,
  exists (select 1 from public.post_likes l
          where l.post_id = p.id and l.user_id = (select auth.uid())) as liked_by_me
from public.posts p
join public.profiles pr on pr.id = p.author_id
where not exists (select 1 from public.blocks b
                  where b.blocker_id = (select auth.uid()) and b.blocked_id = p.author_id);

-- ---------------------------------------------------------------- announcements
create table public.announcements (
  id          uuid primary key default gen_random_uuid(),
  author_id   uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  category    text not null check (category in ('news', 'event', 'transport', 'utility')),
  title       text not null check (char_length(title) between 1 and 120),
  body        text not null check (char_length(body) between 1 and 4000),
  event_at    timestamptz,
  pinned      boolean not null default false,
  created_at  timestamptz not null default now()
);
create index announcements_list_idx on public.announcements (pinned desc, created_at desc);
create index announcements_author_idx on public.announcements (author_id);

alter table public.announcements enable row level security;
create policy "announcements readable by members" on public.announcements
  for select to authenticated using (true);
create policy "staff create announcements" on public.announcements
  for insert to authenticated
  with check ((select private.is_staff()) and author_id = (select auth.uid()));
create policy "staff edit announcements" on public.announcements
  for update to authenticated
  using ((select private.is_staff())) with check ((select private.is_staff()));
create policy "staff delete announcements" on public.announcements
  for delete to authenticated using ((select private.is_staff()));

-- ---------------------------------------------------------------- directory
create table public.directory_entries (
  id           uuid primary key default gen_random_uuid(),
  owner_id     uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  name         text not null check (char_length(name) between 1 and 80),
  category     text not null check (category in
                 ('fishing', 'shop', 'boat', 'health', 'government', 'education', 'food', 'repair', 'other')),
  village      text check (char_length(village) <= 40),
  phone        text check (char_length(phone) <= 20),
  whatsapp     text check (char_length(whatsapp) <= 20),
  description  text check (char_length(description) <= 500),
  verified     boolean not null default false,
  created_at   timestamptz not null default now()
);
create index directory_category_idx on public.directory_entries (category, name);
create index directory_owner_idx on public.directory_entries (owner_id);

-- Only staff can set "verified"
create or replace function private.guard_directory_verified()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if (tg_op = 'INSERT' and new.verified)
     or (tg_op = 'UPDATE' and new.verified is distinct from old.verified) then
    if (select auth.uid()) is not null and not private.is_staff() then
      raise exception 'Only moderators can verify listings';
    end if;
  end if;
  return new;
end;
$$;

create trigger guard_directory_verified
  before insert or update on public.directory_entries
  for each row execute function private.guard_directory_verified();

alter table public.directory_entries enable row level security;
create policy "directory readable by members" on public.directory_entries
  for select to authenticated using (true);
create policy "add own listing" on public.directory_entries
  for insert to authenticated with check (owner_id = (select auth.uid()));
create policy "edit own listing or staff" on public.directory_entries
  for update to authenticated
  using (owner_id = (select auth.uid()) or (select private.is_staff()))
  with check (owner_id = (select auth.uid()) or (select private.is_staff()));
create policy "delete own listing or staff" on public.directory_entries
  for delete to authenticated
  using (owner_id = (select auth.uid()) or (select private.is_staff()));

-- ---------------------------------------------------------------- chat
create table public.conversations (
  id               uuid primary key default gen_random_uuid(),
  is_group         boolean not null default false,
  title            text check (char_length(title) <= 80),
  created_by       uuid not null references public.profiles (id) on delete cascade,
  created_at       timestamptz not null default now(),
  last_message_at  timestamptz not null default now()
);
create index conversations_created_by_idx on public.conversations (created_by);

create table public.conversation_members (
  conversation_id  uuid not null references public.conversations (id) on delete cascade,
  user_id          uuid not null references public.profiles (id) on delete cascade,
  joined_at        timestamptz not null default now(),
  last_read_at     timestamptz not null default now(),
  primary key (conversation_id, user_id)
);
create index conversation_members_user_idx on public.conversation_members (user_id);

create table public.messages (
  id               uuid primary key default gen_random_uuid(),
  conversation_id  uuid not null references public.conversations (id) on delete cascade,
  sender_id        uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  body             text not null check (char_length(body) between 1 and 2000),
  created_at       timestamptz not null default now()
);
create index messages_conversation_idx on public.messages (conversation_id, created_at desc);
create index messages_sender_idx on public.messages (sender_id);

create or replace function private.is_member(conv uuid)
returns boolean language sql stable security definer set search_path = '' as $$
  select exists (
    select 1 from public.conversation_members
    where conversation_id = conv and user_id = (select auth.uid())
  );
$$;

alter table public.conversations enable row level security;
create policy "members see conversations" on public.conversations
  for select to authenticated using ((select private.is_member(id)));

alter table public.conversation_members enable row level security;
create policy "members see co-members" on public.conversation_members
  for select to authenticated using ((select private.is_member(conversation_id)));
create policy "mark own read" on public.conversation_members
  for update to authenticated
  using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()));
create policy "leave conversation" on public.conversation_members
  for delete to authenticated using (user_id = (select auth.uid()));

alter table public.messages enable row level security;
create policy "members read messages" on public.messages
  for select to authenticated using ((select private.is_member(conversation_id)));
create policy "members send messages" on public.messages
  for insert to authenticated
  with check (sender_id = (select auth.uid()) and (select private.is_member(conversation_id)));

create or replace function private.touch_conversation()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  update public.conversations set last_message_at = new.created_at where id = new.conversation_id;
  return new;
end;
$$;

create trigger touch_conversation
  after insert on public.messages
  for each row execute function private.touch_conversation();

-- RPC: open (or reuse) a 1-to-1 chat. Refuses if either side blocked the other.
create or replace function public.start_direct_chat(other_user uuid)
returns uuid language plpgsql security definer set search_path = '' as $$
declare
  me uuid := (select auth.uid());
  conv uuid;
begin
  if me is null then raise exception 'Not signed in'; end if;
  if other_user = me then raise exception 'Cannot chat with yourself'; end if;
  if not exists (select 1 from public.profiles where id = other_user) then
    raise exception 'User not found';
  end if;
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
    insert into public.conversations (is_group, created_by) values (false, me) returning id into conv;
    insert into public.conversation_members (conversation_id, user_id) values (conv, me), (conv, other_user);
  end if;
  return conv;
end;
$$;

-- RPC: create a group chat with the caller plus the given members.
create or replace function public.create_group_chat(group_title text, member_ids uuid[])
returns uuid language plpgsql security definer set search_path = '' as $$
declare
  me uuid := (select auth.uid());
  conv uuid;
begin
  if me is null then raise exception 'Not signed in'; end if;
  if group_title is null or char_length(trim(group_title)) = 0 then
    raise exception 'Group needs a name';
  end if;
  if coalesce(array_length(member_ids, 1), 0) > 255 then raise exception 'Too many members'; end if;

  insert into public.conversations (is_group, title, created_by)
  values (true, left(trim(group_title), 80), me) returning id into conv;

  insert into public.conversation_members (conversation_id, user_id)
  select conv, u.id from public.profiles u
  where u.id = me or u.id = any (member_ids)
  on conflict do nothing;
  return conv;
end;
$$;

revoke execute on function public.start_direct_chat(uuid) from public, anon;
revoke execute on function public.create_group_chat(text, uuid[]) from public, anon;
grant execute on function public.start_direct_chat(uuid) to authenticated;
grant execute on function public.create_group_chat(text, uuid[]) to authenticated;

-- Realtime for chat
alter publication supabase_realtime add table public.messages;

-- ---------------------------------------------------------------- lock out anon
revoke all on all tables in schema public from anon;
revoke all on public.posts_feed from anon;
