-- Messaging v2: attachments, replies, edits, reactions, forwarding, per-user deletes, chat settings,
-- group roles and permissions, read receipts, presence, private realtime channels and storage cleanup.
-- Existing conversations, members and messages are kept; every change below is additive or a
-- tightening of who can do what.

-- =========================================================== messages
alter table public.messages
  add column if not exists kind text not null default 'text'
    check (kind in ('text', 'image', 'video', 'file', 'voice')),
  add column if not exists attachment_path text check (char_length(attachment_path) <= 300),
  add column if not exists attachment_name text check (char_length(attachment_name) <= 200),
  add column if not exists attachment_size bigint check (attachment_size between 0 and 26214400),
  add column if not exists attachment_mime text check (char_length(attachment_mime) <= 120),
  add column if not exists duration_ms integer check (duration_ms between 0 and 3600000),
  add column if not exists reply_to uuid references public.messages (id) on delete set null,
  add column if not exists forwarded boolean not null default false,
  add column if not exists edited_at timestamptz;

-- A message is text, an attachment, or an attachment with a caption.
alter table public.messages drop constraint if exists messages_body_check;
alter table public.messages add constraint messages_body_check
  check (char_length(body) <= 2000 and (char_length(body) >= 1 or attachment_path is not null));
-- Text messages have no file; every other kind has exactly one, stored in
-- chat-media/<conversation>/<sender>/..., so a file can't be attached to another chat.
alter table public.messages add constraint messages_attachment_shape check (
  (kind = 'text' and attachment_path is null)
  or (kind <> 'text' and attachment_path is not null
      and split_part(attachment_path, '/', 1) = conversation_id::text
      and split_part(attachment_path, '/', 2) = sender_id::text)
);
create index if not exists messages_reply_idx on public.messages (reply_to) where reply_to is not null;
create index if not exists messages_attachment_idx on public.messages (attachment_path) where attachment_path is not null;

-- =========================================================== conversations and members
alter table public.conversations
  add column if not exists description text check (char_length(description) <= 500),
  add column if not exists only_admins_send boolean not null default false,
  add column if not exists only_admins_edit boolean not null default false;

alter table public.conversation_members
  add column if not exists role text not null default 'member' check (role in ('admin', 'member'));

-- Existing groups: their creator (if still a member) becomes the admin; groups without one get
-- their longest-standing member.
update public.conversation_members cm set role = 'admin'
from public.conversations c
where c.id = cm.conversation_id and c.is_group and c.created_by = cm.user_id;
update public.conversation_members cm set role = 'admin'
where (cm.conversation_id, cm.user_id) in (
  select distinct on (m.conversation_id) m.conversation_id, m.user_id
  from public.conversation_members m
  join public.conversations c on c.id = m.conversation_id and c.is_group
  where not exists (select 1 from public.conversation_members a
                    where a.conversation_id = m.conversation_id and a.role = 'admin')
  order by m.conversation_id, m.joined_at, m.user_id
);

-- Members' rows are visible to the other members (read receipts, roles). Nobody edits them
-- directly any more: reading, roles and settings all go through the functions below.
drop policy if exists "mark own read" on public.conversation_members;

-- Personal, private per-chat settings: only the owner ever sees these.
create table if not exists public.chat_settings (
  user_id          uuid not null references public.profiles (id) on delete cascade,
  conversation_id  uuid not null references public.conversations (id) on delete cascade,
  cleared_at       timestamptz,          -- messages up to here are gone for this user
  hidden           boolean not null default false,  -- chat deleted from this user's list
  archived         boolean not null default false,
  pinned_at        timestamptz,
  muted_until      timestamptz,
  marked_unread    boolean not null default false,
  primary key (user_id, conversation_id)
);
create index if not exists chat_settings_conversation_idx on public.chat_settings (conversation_id);
alter table public.chat_settings enable row level security;
create policy "own chat settings" on public.chat_settings
  for select to authenticated using (user_id = (select auth.uid()));

-- Messages removed for one person only ("Delete for me").
create table if not exists public.message_hidden (
  user_id     uuid not null references public.profiles (id) on delete cascade,
  message_id  uuid not null references public.messages (id) on delete cascade,
  created_at  timestamptz not null default now(),
  primary key (user_id, message_id)
);
create index if not exists message_hidden_message_idx on public.message_hidden (message_id);
alter table public.message_hidden enable row level security;
create policy "own hidden messages" on public.message_hidden
  for select to authenticated using (user_id = (select auth.uid()));

-- One emoji reaction per person per message.
create table if not exists public.message_reactions (
  message_id       uuid not null references public.messages (id) on delete cascade,
  user_id          uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  conversation_id  uuid not null references public.conversations (id) on delete cascade,
  emoji            text not null check (char_length(emoji) between 1 and 16),
  created_at       timestamptz not null default now(),
  primary key (message_id, user_id)
);
create index if not exists message_reactions_conversation_idx on public.message_reactions (conversation_id);
create index if not exists message_reactions_user_idx on public.message_reactions (user_id);

-- Presence: when someone was last in the app.
alter table public.profiles add column if not exists last_seen_at timestamptz;

-- =========================================================== helpers
create or replace function private.is_member_text(conv text)
returns boolean language sql stable security definer set search_path = '' as $$
  select case when conv ~ '^[0-9a-fA-F-]{36}$' then private.is_member(conv::uuid) else false end;
$$;

create or replace function private.is_conv_admin(conv uuid)
returns boolean language sql stable security definer set search_path = '' as $$
  select exists (select 1 from public.conversation_members
                 where conversation_id = conv and user_id = (select auth.uid()) and role = 'admin');
$$;

create or replace function private.can_send(conv uuid)
returns boolean language sql stable security definer set search_path = '' as $$
  select exists (
    select 1 from public.conversation_members m
    join public.conversations c on c.id = m.conversation_id
    where m.conversation_id = conv and m.user_id = (select auth.uid())
      and (not c.only_admins_send or m.role = 'admin')
  );
$$;

-- Can I see this message? Member, not cleared or deleted for me, and (in groups) not from someone I blocked.
create or replace function private.message_visible(conv uuid, msg uuid, sender uuid, created timestamptz)
returns boolean language sql stable security definer set search_path = '' as $$
  select private.is_member(conv)
    and not exists (select 1 from public.chat_settings s
                    where s.user_id = (select auth.uid()) and s.conversation_id = conv
                      and s.cleared_at is not null and created <= s.cleared_at)
    and not exists (select 1 from public.message_hidden h
                    where h.user_id = (select auth.uid()) and h.message_id = msg)
    and not (private.is_group(conv) and private.i_blocked(sender));
$$;

-- =========================================================== message policies
drop policy if exists "members read messages" on public.messages;
create policy "members read messages" on public.messages
  for select to authenticated using (private.message_visible(conversation_id, id, sender_id, created_at));

drop policy if exists "members send messages" on public.messages;
create policy "members send messages" on public.messages
  for insert to authenticated with check (
    sender_id = (select auth.uid())
    and (select private.is_active())
    and private.can_send(conversation_id)
    and edited_at is null
  );

-- Unsend: the sender, or a moderator, removes it for everyone (the row itself is deleted).
drop policy if exists "delete own messages" on public.messages;
create policy "unsend own messages" on public.messages
  for delete to authenticated using (sender_id = (select auth.uid()) or (select private.is_staff()));

alter table public.message_reactions enable row level security;
create policy "members see reactions" on public.message_reactions
  for select to authenticated using ((select private.is_member(conversation_id)));
create policy "react as myself" on public.message_reactions
  for insert to authenticated
  with check (user_id = (select auth.uid()) and (select private.is_active()) and private.is_member(conversation_id));
create policy "change own reaction" on public.message_reactions
  for update to authenticated
  using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()));
create policy "remove own reaction" on public.message_reactions
  for delete to authenticated using (user_id = (select auth.uid()));

-- Replies must stay inside their chat; a reaction always belongs to its message's chat.
create or replace function private.guard_message_reply()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if new.reply_to is not null and not exists (
    select 1 from public.messages r where r.id = new.reply_to and r.conversation_id = new.conversation_id
  ) then
    raise exception 'Reply must be in the same chat';
  end if;
  return new;
end;
$$;
drop trigger if exists guard_message_reply on public.messages;
create trigger guard_message_reply before insert on public.messages
  for each row execute function private.guard_message_reply();

create or replace function private.reaction_conversation()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  new.conversation_id := (select conversation_id from public.messages where id = new.message_id);
  if new.conversation_id is null then raise exception 'Message not found'; end if;
  return new;
end;
$$;
drop trigger if exists reaction_conversation on public.message_reactions;
create trigger reaction_conversation before insert or update on public.message_reactions
  for each row execute function private.reaction_conversation();

-- A new message brings a deleted chat back into everyone's list (like any messenger).
create or replace function private.touch_conversation()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  update public.conversations set last_message_at = new.created_at where id = new.conversation_id;
  update public.chat_settings set hidden = false where conversation_id = new.conversation_id and hidden;
  return new;
end;
$$;

-- =========================================================== storage cleanup queue
-- Files can't be deleted from SQL (Storage protects its tables), so deletes queue the file and the
-- storage-cleanup Edge Function removes it through the Storage API, with retries.
create table if not exists private.storage_cleanup (
  id           bigserial primary key,
  bucket       text not null,
  path         text not null,
  attempts     integer not null default 0,
  last_error   text,
  next_try_at  timestamptz not null default now(),
  created_at   timestamptz not null default now(),
  unique (bucket, path)
);

create or replace function private.queue_file(b text, p text)
returns void language sql security definer set search_path = '' as $$
  insert into private.storage_cleanup (bucket, path) values (b, p)
  on conflict (bucket, path) do update set next_try_at = least(private.storage_cleanup.next_try_at, now());
$$;

-- Public bucket URL -> object path, or null if it isn't one of ours.
create or replace function private.public_object_path(url text, b text)
returns text language sql immutable set search_path = '' as $$
  select nullif(split_part(url, '/storage/v1/object/public/' || b || '/', 2), '');
$$;

create or replace function private.cleanup_message_file()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if old.attachment_path is not null and not exists (
    select 1 from public.messages where attachment_path = old.attachment_path and id <> old.id
  ) then
    perform private.queue_file('chat-media', old.attachment_path);
  end if;
  return null;
end;
$$;
drop trigger if exists cleanup_message_file on public.messages;
create trigger cleanup_message_file after delete on public.messages
  for each row execute function private.cleanup_message_file();

create or replace function private.cleanup_post_image()
returns trigger language plpgsql security definer set search_path = '' as $$
declare p text := private.public_object_path(old.image_url, 'post-images');
begin
  if p is not null and (tg_op = 'DELETE' or new.image_url is distinct from old.image_url) then
    perform private.queue_file('post-images', p);
  end if;
  return null;
end;
$$;
drop trigger if exists cleanup_post_image on public.posts;
create trigger cleanup_post_image after delete or update of image_url on public.posts
  for each row execute function private.cleanup_post_image();

create or replace function private.cleanup_avatar()
returns trigger language plpgsql security definer set search_path = '' as $$
declare p text := private.public_object_path(old.avatar_url, 'avatars');
begin
  if p is not null and (tg_op = 'DELETE' or new.avatar_url is distinct from old.avatar_url) then
    perform private.queue_file('avatars', p);
  end if;
  return null;
end;
$$;
drop trigger if exists cleanup_avatar on public.profiles;
create trigger cleanup_avatar after delete or update of avatar_url on public.profiles
  for each row execute function private.cleanup_avatar();

-- Uploads nothing points at (an app closed mid-send, old photos from before this cleanup existed).
-- Only files older than a day, so an upload that is about to be sent is never touched.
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
              select 1 from public.profiles u where private.public_object_path(u.avatar_url, 'avatars') = o.name))
      )
    limit 500
  )
  insert into private.storage_cleanup (bucket, path)
  select bucket_id, name from orphans
  on conflict (bucket, path) do nothing;
  get diagnostics n = row_count;
  return n;
end;
$$;

-- Used only by the storage-cleanup Edge Function (service role). Hands out due files that are
-- still unreferenced right now; anything that became referenced again is dropped from the queue.
create or replace function public.cleanup_claim(max_items integer default 200)
returns table (id bigint, bucket text, path text)
language plpgsql security definer set search_path = '' as $$
#variable_conflict use_column
begin
  delete from private.storage_cleanup q
  where (q.bucket = 'chat-media' and exists (select 1 from public.messages m where m.attachment_path = q.path))
     or (q.bucket = 'post-images' and exists (
           select 1 from public.posts p where private.public_object_path(p.image_url, 'post-images') = q.path))
     or (q.bucket = 'avatars' and exists (
           select 1 from public.profiles u where private.public_object_path(u.avatar_url, 'avatars') = q.path));
  return query
    update private.storage_cleanup q
    set next_try_at = now() + interval '10 minutes'   -- lease: not handed out twice at once
    where q.id in (select x.id from private.storage_cleanup x
                   where x.next_try_at <= now() and x.attempts < 10
                   order by x.next_try_at limit greatest(1, least(max_items, 500))
                   for update skip locked)
    returning q.id, q.bucket, q.path;
end;
$$;

create or replace function public.cleanup_report(done_ids bigint[], failed_ids bigint[], error text default null)
returns void language plpgsql security definer set search_path = '' as $$
begin
  delete from private.storage_cleanup where id = any (coalesce(done_ids, '{}'));
  update private.storage_cleanup
  set attempts = attempts + 1,
      last_error = left(error, 500),
      -- back off: 2, 4, 8 ... minutes, up to a day
      next_try_at = now() + least(interval '1 day', make_interval(mins => power(2, attempts + 1)::int))
  where id = any (coalesce(failed_ids, '{}'));
end;
$$;
revoke execute on function public.cleanup_claim(integer) from public, anon, authenticated;
revoke execute on function public.cleanup_report(bigint[], bigint[], text) from public, anon, authenticated;
grant execute on function public.cleanup_claim(integer) to service_role;
grant execute on function public.cleanup_report(bigint[], bigint[], text) to service_role;

-- Messages nobody can see any more (everyone cleared or deleted them for themselves) are removed
-- for real, which also queues their files. A chat with no members left is deleted entirely.
create or replace function private.purge_conversation(conv uuid)
returns void language plpgsql security definer set search_path = '' as $$
begin
  if not exists (select 1 from public.conversations where id = conv) then return; end if;
  if not exists (select 1 from public.conversation_members where conversation_id = conv) then
    delete from public.conversations where id = conv;
    return;
  end if;
  delete from public.messages m
  where m.conversation_id = conv
    and not exists (
      select 1 from public.conversation_members cm
      left join public.chat_settings s on s.user_id = cm.user_id and s.conversation_id = conv
      where cm.conversation_id = conv
        and (s.cleared_at is null or m.created_at > s.cleared_at)
        and not exists (select 1 from public.message_hidden h where h.user_id = cm.user_id and h.message_id = m.id)
    );
end;
$$;

-- When someone leaves or is removed: drop their private state, keep the group with an admin,
-- and clean up what nobody can see any more.
create or replace function private.after_member_left()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if not exists (select 1 from public.conversations where id = old.conversation_id) then
    return null;  -- the whole chat is being deleted
  end if;
  delete from public.chat_settings where user_id = old.user_id and conversation_id = old.conversation_id;
  delete from public.message_hidden h using public.messages m
  where h.message_id = m.id and h.user_id = old.user_id and m.conversation_id = old.conversation_id;
  if old.role = 'admin' and not exists (
    select 1 from public.conversation_members where conversation_id = old.conversation_id and role = 'admin'
  ) then
    update public.conversation_members set role = 'admin'
    where (conversation_id, user_id) = (
      select conversation_id, user_id from public.conversation_members
      where conversation_id = old.conversation_id order by joined_at, user_id limit 1
    );
  end if;
  perform private.purge_conversation(old.conversation_id);
  return null;
end;
$$;
drop trigger if exists after_member_left on public.conversation_members;
create trigger after_member_left after delete on public.conversation_members
  for each row execute function private.after_member_left();

-- =========================================================== functions the app calls
create or replace function private.ensure_settings(conv uuid)
returns void language sql security definer set search_path = '' as $$
  insert into public.chat_settings (user_id, conversation_id) values ((select auth.uid()), conv)
  on conflict do nothing;
$$;

create or replace function private.require_member(conv uuid)
returns void language plpgsql stable security definer set search_path = '' as $$
begin
  if (select auth.uid()) is null then raise exception 'Not signed in'; end if;
  if not private.is_member(conv) then raise exception 'You are not in this chat'; end if;
end;
$$;

-- Edit my own message (text or caption), within 24 hours.
create or replace function public.edit_message(msg uuid, new_body text)
returns void language plpgsql security definer set search_path = '' as $$
declare m public.messages;
begin
  select * into m from public.messages where id = msg;
  if m.id is null or m.sender_id <> (select auth.uid()) then raise exception 'You can only edit your own messages'; end if;
  if not private.is_active() then raise exception 'Your account is suspended'; end if;
  if m.forwarded then raise exception 'Forwarded messages can''t be edited'; end if;
  if m.created_at < now() - interval '24 hours' then raise exception 'Messages can only be edited for 24 hours'; end if;
  new_body := coalesce(trim(new_body), '');
  if char_length(new_body) > 2000 then raise exception 'Message is too long'; end if;
  if new_body = '' and m.attachment_path is null then raise exception 'Message can''t be empty'; end if;
  if new_body = m.body then return; end if;
  update public.messages set body = new_body, edited_at = now() where id = msg;
end;
$$;

-- Delete for me: hide messages from my own history only.
create or replace function public.delete_messages_for_me(msg_ids uuid[])
returns void language plpgsql security definer set search_path = '' as $$
declare conv uuid;
begin
  if (select auth.uid()) is null then raise exception 'Not signed in'; end if;
  insert into public.message_hidden (user_id, message_id)
  select (select auth.uid()), m.id from public.messages m
  where m.id = any (msg_ids) and private.is_member(m.conversation_id)
  on conflict do nothing;
  for conv in select distinct m.conversation_id from public.messages m where m.id = any (msg_ids) loop
    perform private.purge_conversation(conv);
  end loop;
end;
$$;

-- Clear chat history (for me): everything up to now disappears from my view.
create or replace function public.clear_chat(conv uuid)
returns void language plpgsql security definer set search_path = '' as $$
begin
  perform private.require_member(conv);
  perform private.ensure_settings(conv);
  update public.chat_settings set cleared_at = now(), marked_unread = false
  where user_id = (select auth.uid()) and conversation_id = conv;
  delete from public.message_hidden h using public.messages m
  where h.message_id = m.id and h.user_id = (select auth.uid()) and m.conversation_id = conv;
  perform private.purge_conversation(conv);
end;
$$;

-- Delete chat (for me): clears my history and removes it from my list until someone writes again.
-- For groups this does not leave the group; leave_chat does.
create or replace function public.delete_chat_for_me(conv uuid)
returns void language plpgsql security definer set search_path = '' as $$
begin
  perform public.clear_chat(conv);
  update public.chat_settings set hidden = true, archived = false, pinned_at = null
  where user_id = (select auth.uid()) and conversation_id = conv;
end;
$$;

create or replace function public.leave_chat(conv uuid)
returns void language plpgsql security definer set search_path = '' as $$
begin
  perform private.require_member(conv);
  delete from public.conversation_members where conversation_id = conv and user_id = (select auth.uid());
end;
$$;

-- Personal chat settings. A null argument leaves that setting as it is.
-- mute_hours: 0 = unmute, -1 = always, otherwise that many hours.
create or replace function public.set_chat_settings(
  conv uuid, archive boolean default null, pin boolean default null,
  mute_hours integer default null, unread boolean default null
)
returns void language plpgsql security definer set search_path = '' as $$
declare me uuid := (select auth.uid());
begin
  perform private.require_member(conv);
  perform private.ensure_settings(conv);
  if pin and (select count(*) from public.chat_settings
              where user_id = me and pinned_at is not null and conversation_id <> conv) >= 3 then
    raise exception 'You can pin up to 3 chats';
  end if;
  update public.chat_settings set
    archived = coalesce(archive, archived),
    pinned_at = case when pin is null then pinned_at when pin then coalesce(pinned_at, now()) else null end,
    muted_until = case when mute_hours is null then muted_until
                       when mute_hours = 0 then null
                       when mute_hours < 0 then 'infinity'::timestamptz
                       else now() + make_interval(hours => least(mute_hours, 8760)) end,
    marked_unread = coalesce(unread, marked_unread)
  where user_id = me and conversation_id = conv;
end;
$$;

create or replace function public.mark_conversation_read(conv uuid)
returns void language plpgsql security definer set search_path = '' as $$
begin
  update public.conversation_members set last_read_at = now()
  where conversation_id = conv and user_id = (select auth.uid());
  update public.chat_settings set marked_unread = false
  where conversation_id = conv and user_id = (select auth.uid()) and marked_unread;
end;
$$;

create or replace function public.touch_last_seen()
returns void language sql security definer set search_path = '' as $$
  update public.profiles set last_seen_at = now() where id = (select auth.uid());
$$;

-- ----------------------------------------------------------- groups
create or replace function public.create_group_chat(group_title text, member_ids uuid[])
returns uuid language plpgsql security definer set search_path = '' as $$
declare
  me uuid := (select auth.uid());
  conv uuid;
begin
  if me is null then raise exception 'Not signed in'; end if;
  if not private.is_active() then raise exception 'Your account is suspended'; end if;
  if group_title is null or char_length(trim(group_title)) = 0 then raise exception 'Group needs a name'; end if;
  if coalesce(array_length(member_ids, 1), 0) > 255 then raise exception 'Too many members'; end if;

  insert into public.conversations (is_group, title, created_by)
  values (true, left(trim(group_title), 80), me) returning id into conv;

  insert into public.conversation_members (conversation_id, user_id, role)
  select conv, u.id, case when u.id = me then 'admin' else 'member' end from public.profiles u
  where (u.id = me or u.id = any (member_ids))
    and not exists (select 1 from public.blocks b
                    where (b.blocker_id = u.id and b.blocked_id = me)
                       or (b.blocker_id = me and b.blocked_id = u.id))
  on conflict do nothing;
  return conv;
end;
$$;

-- Admins add people (fixes: a creator who had left could still add members).
create or replace function public.add_group_members(conv uuid, member_ids uuid[])
returns void language plpgsql security definer set search_path = '' as $$
declare me uuid := (select auth.uid());
begin
  if me is null then raise exception 'Not signed in'; end if;
  if not private.is_group(conv) or not private.is_conv_admin(conv) then
    raise exception 'Only group admins can add people';
  end if;
  if not private.is_active() then raise exception 'Your account is suspended'; end if;
  if coalesce(array_length(member_ids, 1), 0) > 255
     or (select count(*) from public.conversation_members where conversation_id = conv)
        + coalesce(array_length(member_ids, 1), 0) > 512 then
    raise exception 'Too many members';
  end if;
  insert into public.conversation_members (conversation_id, user_id)
  select conv, u.id from public.profiles u
  where u.id = any (member_ids)
    and not exists (select 1 from public.blocks b
                    where (b.blocker_id = u.id and b.blocked_id = me)
                       or (b.blocker_id = me and b.blocked_id = u.id))
  on conflict do nothing;
end;
$$;

create or replace function public.update_group(
  conv uuid, new_title text default null, new_description text default null,
  admins_only_send boolean default null, admins_only_edit boolean default null
)
returns void language plpgsql security definer set search_path = '' as $$
declare c public.conversations;
begin
  perform private.require_member(conv);
  select * into c from public.conversations where id = conv;
  if not c.is_group then raise exception 'Not a group'; end if;
  if (new_title is not null or new_description is not null)
     and c.only_admins_edit and not private.is_conv_admin(conv) then
    raise exception 'Only admins can edit this group';
  end if;
  if (admins_only_send is not null or admins_only_edit is not null) and not private.is_conv_admin(conv) then
    raise exception 'Only admins can change group settings';
  end if;
  if new_title is not null and char_length(trim(new_title)) = 0 then raise exception 'Group needs a name'; end if;
  update public.conversations set
    title = coalesce(left(trim(new_title), 80), title),
    description = case when new_description is null then description
                       else nullif(left(trim(new_description), 500), '') end,
    only_admins_send = coalesce(admins_only_send, only_admins_send),
    only_admins_edit = coalesce(admins_only_edit, only_admins_edit)
  where id = conv;
end;
$$;

create or replace function public.set_member_role(conv uuid, member uuid, new_role text)
returns void language plpgsql security definer set search_path = '' as $$
begin
  if not private.is_group(conv) or not private.is_conv_admin(conv) then raise exception 'Only group admins can do that'; end if;
  if new_role not in ('admin', 'member') then raise exception 'Unknown role'; end if;
  if new_role = 'member' and (select count(*) from public.conversation_members
                              where conversation_id = conv and role = 'admin' and user_id <> member) = 0 then
    raise exception 'A group needs at least one admin';
  end if;
  update public.conversation_members set role = new_role where conversation_id = conv and user_id = member;
  if not found then raise exception 'Not a member'; end if;
end;
$$;

create or replace function public.remove_group_member(conv uuid, member uuid)
returns void language plpgsql security definer set search_path = '' as $$
begin
  if not private.is_group(conv) or not private.is_conv_admin(conv) then raise exception 'Only group admins can remove people'; end if;
  if member = (select auth.uid()) then raise exception 'Use Exit group to leave'; end if;
  delete from public.conversation_members where conversation_id = conv and user_id = member;
end;
$$;

-- Suspended accounts can't open new chats either.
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
    insert into public.conversations (is_group, created_by) values (false, me) returning id into conv;
    insert into public.conversation_members (conversation_id, user_id) values (conv, me), (conv, other_user);
  else
    -- Re-opening a chat I had deleted brings it back to my list.
    update public.chat_settings set hidden = false where user_id = me and conversation_id = conv;
  end if;
  return conv;
end;
$$;

-- Chat list: settings, last visible message and its type. security invoker, so message RLS
-- (membership, cleared history, deleted-for-me, blocks) applies to the last message and unread count.
drop function if exists public.my_conversations();
create function public.my_conversations()
returns table (
  id uuid, is_group boolean, title text, created_by uuid, last_message_at timestamptz,
  other_user_id uuid, other_name text, other_avatar text, other_last_seen timestamptz,
  last_body text, last_sender_id uuid, last_kind text, last_at timestamptz,
  unread integer, member_count integer,
  archived boolean, pinned_at timestamptz, muted_until timestamptz, marked_unread boolean, my_role text
)
language sql stable security invoker set search_path = '' as $$
  select
    c.id, c.is_group, c.title, c.created_by, c.last_message_at,
    o.user_id, p.full_name, p.avatar_url, p.last_seen_at,
    lm.body, lm.sender_id, lm.kind, lm.created_at,
    (select count(*)::int from public.messages m
      where m.conversation_id = c.id and m.created_at > me.last_read_at
        and m.sender_id <> (select auth.uid())),
    (select count(*)::int from public.conversation_members x where x.conversation_id = c.id),
    coalesce(s.archived, false), s.pinned_at, s.muted_until, coalesce(s.marked_unread, false), me.role
  from public.conversation_members me
  join public.conversations c on c.id = me.conversation_id
  left join public.chat_settings s on s.user_id = me.user_id and s.conversation_id = c.id
  left join lateral (
    select cm.user_id from public.conversation_members cm
    where cm.conversation_id = c.id and cm.user_id <> (select auth.uid()) and not c.is_group
    limit 1
  ) o on true
  left join public.profiles p on p.id = o.user_id
  left join lateral (
    select m.body, m.sender_id, m.kind, m.created_at from public.messages m
    where m.conversation_id = c.id order by m.created_at desc, m.id desc limit 1
  ) lm on true
  where me.user_id = (select auth.uid())
    and not coalesce(s.hidden, false)
    -- An empty chat someone else opened with you stays hidden until they actually write.
    and (lm.created_at is not null or c.created_by = (select auth.uid()) or c.is_group)
  order by s.pinned_at desc nulls last, c.last_message_at desc
  limit 300;
$$;

-- Moderators removing a reported message: same as unsend (files are queued by the trigger).
-- (resolve_report already deletes the row.)

do $$
declare f text;
begin
  foreach f in array array[
    'public.edit_message(uuid, text)', 'public.delete_messages_for_me(uuid[])', 'public.clear_chat(uuid)',
    'public.delete_chat_for_me(uuid)', 'public.leave_chat(uuid)',
    'public.set_chat_settings(uuid, boolean, boolean, integer, boolean)',
    'public.mark_conversation_read(uuid)', 'public.touch_last_seen()',
    'public.create_group_chat(text, uuid[])', 'public.add_group_members(uuid, uuid[])',
    'public.update_group(uuid, text, text, boolean, boolean)', 'public.set_member_role(uuid, uuid, text)',
    'public.remove_group_member(uuid, uuid)', 'public.start_direct_chat(uuid)', 'public.my_conversations()'
  ] loop
    execute format('revoke execute on function %s from public, anon', f);
    execute format('grant execute on function %s to authenticated', f);
  end loop;
end;
$$;

-- =========================================================== storage: chat media (private)
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('chat-media', 'chat-media', false, 26214400, array[
  'image/jpeg', 'image/png', 'image/webp', 'image/gif',
  'video/mp4', 'video/3gpp', 'video/webm', 'video/quicktime',
  'audio/mp4', 'audio/aac', 'audio/mpeg', 'audio/ogg', 'audio/webm', 'audio/x-m4a', 'audio/amr',
  'application/pdf', 'text/plain', 'text/csv', 'application/zip',
  'application/msword', 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
  'application/vnd.ms-excel', 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  'application/vnd.ms-powerpoint', 'application/vnd.openxmlformats-officedocument.presentationml.presentation',
  'application/octet-stream'
])
on conflict (id) do nothing;

-- Files live at chat-media/<conversation>/<sender>/<file>: members of that chat can read them,
-- only the sender can upload into their own folder, and only while they can send there.
create policy "chat media readable by members" on storage.objects
  for select to authenticated
  using (bucket_id = 'chat-media' and private.is_member_text((storage.foldername(name))[1]));
create policy "chat media upload by sender" on storage.objects
  for insert to authenticated
  with check (
    bucket_id = 'chat-media'
    and (storage.foldername(name))[2] = (select auth.uid())::text
    and private.is_member_text((storage.foldername(name))[1])
    and (select private.is_active())
  );
create policy "chat media delete by sender" on storage.objects
  for delete to authenticated
  using (bucket_id = 'chat-media' and (storage.foldername(name))[2] = (select auth.uid())::text);

-- =========================================================== realtime
-- Edits, unsends, reactions, read receipts and group changes arrive live. Realtime applies
-- each table's select policy, so people only receive rows they're allowed to read.
do $$
begin
  if not exists (select 1 from pg_publication_tables where pubname = 'supabase_realtime' and tablename = 'message_reactions') then
    alter publication supabase_realtime add table public.message_reactions;
  end if;
  if not exists (select 1 from pg_publication_tables where pubname = 'supabase_realtime' and tablename = 'conversation_members') then
    alter publication supabase_realtime add table public.conversation_members;
  end if;
  if not exists (select 1 from pg_publication_tables where pubname = 'supabase_realtime' and tablename = 'conversations') then
    alter publication supabase_realtime add table public.conversations;
  end if;
  if not exists (select 1 from pg_publication_tables where pubname = 'supabase_realtime' and tablename = 'chat_settings') then
    alter publication supabase_realtime add table public.chat_settings;
  end if;
end;
$$;

-- Private channels for typing indicators and online presence:
-- "chat:<conversation id>" only for that chat's members, "presence:online" for signed-in people.
create policy "chat channel members receive" on realtime.messages
  for select to authenticated
  using (
    realtime.messages.extension in ('broadcast', 'presence')
    and (
      (realtime.topic() like 'chat:%' and private.is_member_text(substr(realtime.topic(), 6)))
      or realtime.topic() = 'presence:online'
    )
  );
create policy "chat channel members send" on realtime.messages
  for insert to authenticated
  with check (
    realtime.messages.extension in ('broadcast', 'presence')
    and (
      (realtime.topic() like 'chat:%' and private.is_member_text(substr(realtime.topic(), 6)))
      or realtime.topic() = 'presence:online'
    )
  );
