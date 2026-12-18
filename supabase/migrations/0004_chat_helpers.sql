-- Chat helpers for M5.

-- Chat list in one call: title/avatar of the other person for 1-to-1 chats, last message, unread count.
-- security invoker: the caller's RLS applies, so only their own conversations come back.
create or replace function public.my_conversations()
returns table (
  id uuid,
  is_group boolean,
  title text,
  created_by uuid,
  last_message_at timestamptz,
  other_user_id uuid,
  other_name text,
  other_avatar text,
  last_body text,
  last_sender_id uuid,
  unread integer,
  member_count integer
)
language sql stable security invoker set search_path = '' as $$
  select
    c.id, c.is_group, c.title, c.created_by, c.last_message_at,
    o.user_id, p.full_name, p.avatar_url,
    lm.body, lm.sender_id,
    (select count(*)::int from public.messages m
      where m.conversation_id = c.id and m.created_at > me.last_read_at
        and m.sender_id <> (select auth.uid())),
    (select count(*)::int from public.conversation_members x where x.conversation_id = c.id)
  from public.conversation_members me
  join public.conversations c on c.id = me.conversation_id
  left join lateral (
    select cm.user_id from public.conversation_members cm
    where cm.conversation_id = c.id and cm.user_id <> (select auth.uid()) and not c.is_group
    limit 1
  ) o on true
  left join public.profiles p on p.id = o.user_id
  left join lateral (
    select m.body, m.sender_id from public.messages m
    where m.conversation_id = c.id order by m.created_at desc limit 1
  ) lm on true
  where me.user_id = (select auth.uid())
    -- An empty chat someone else opened with you stays hidden until they actually write.
    and (lm.body is not null or c.created_by = (select auth.uid()))
  order by c.last_message_at desc
  limit 200;
$$;
revoke execute on function public.my_conversations() from public, anon;
grant execute on function public.my_conversations() to authenticated;

-- No messages in a 1-to-1 chat once either person has blocked the other.
create or replace function private.guard_direct_block()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if exists (
    select 1 from public.conversations c
    join public.conversation_members o on o.conversation_id = c.id and o.user_id <> new.sender_id
    join public.blocks b on (b.blocker_id = new.sender_id and b.blocked_id = o.user_id)
                         or (b.blocker_id = o.user_id and b.blocked_id = new.sender_id)
    where c.id = new.conversation_id and not c.is_group
  ) then
    raise exception 'Chat not available';
  end if;
  return new;
end;
$$;
create trigger guard_direct_block
  before insert on public.messages
  for each row execute function private.guard_direct_block();

-- Senders can delete their own messages.
create policy "delete own messages" on public.messages
  for delete to authenticated using (sender_id = (select auth.uid()));

-- The group's creator can add people later.
create or replace function public.add_group_members(conv uuid, member_ids uuid[])
returns void language plpgsql security definer set search_path = '' as $$
declare me uuid := (select auth.uid());
begin
  if me is null then raise exception 'Not signed in'; end if;
  if not exists (select 1 from public.conversations where id = conv and is_group and created_by = me) then
    raise exception 'Only the group creator can add people';
  end if;
  if coalesce(array_length(member_ids, 1), 0) > 255 then raise exception 'Too many members'; end if;
  insert into public.conversation_members (conversation_id, user_id)
  select conv, u.id from public.profiles u where u.id = any (member_ids)
  on conflict do nothing;
end;
$$;
revoke execute on function public.add_group_members(uuid, uuid[]) from public, anon;
grant execute on function public.add_group_members(uuid, uuid[]) to authenticated;

-- Mark a chat read using the server clock (a phone with the wrong time can't leave it stuck unread).
create or replace function public.mark_conversation_read(conv uuid)
returns void language sql security invoker set search_path = '' as $$
  update public.conversation_members set last_read_at = now()
  where conversation_id = conv and user_id = (select auth.uid());
$$;
revoke execute on function public.mark_conversation_read(uuid) from public, anon;
grant execute on function public.mark_conversation_read(uuid) to authenticated;

-- The server sets message time, so a modified app can't backdate or future-date messages.
create or replace function private.message_server_time()
returns trigger language plpgsql set search_path = '' as $$
begin
  new.created_at := now();
  return new;
end;
$$;
create trigger message_server_time
  before insert on public.messages
  for each row execute function private.message_server_time();
