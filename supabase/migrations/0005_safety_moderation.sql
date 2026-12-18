-- M6: safety and moderation.

-- ------------------------------------------------------------ helpers
create or replace function private.i_blocked(other uuid)
returns boolean language sql stable security definer set search_path = '' as $$
  select exists (select 1 from public.blocks where blocker_id = (select auth.uid()) and blocked_id = other);
$$;

create or replace function private.is_group(conv uuid)
returns boolean language sql stable security definer set search_path = '' as $$
  select coalesce((select is_group from public.conversations where id = conv), false);
$$;

-- ------------------------------------------------------------ hide people you blocked
-- (posts were already hidden by the posts_feed view)
drop policy "comments readable by members" on public.comments;
create policy "comments readable by members" on public.comments
  for select to authenticated using (not (select private.i_blocked(author_id)));

drop policy "announcements readable by members" on public.announcements;
create policy "announcements readable by members" on public.announcements
  for select to authenticated using (not (select private.i_blocked(author_id)));

drop policy "directory readable by members" on public.directory_entries;
create policy "directory readable by members" on public.directory_entries
  for select to authenticated using (not (select private.i_blocked(owner_id)));

-- In groups you stop seeing their messages (also live, since Realtime applies these policies).
-- A 1-to-1 chat keeps its history; blocking already stops new messages there.
drop policy "members read messages" on public.messages;
create policy "members read messages" on public.messages
  for select to authenticated using (
    (select private.is_member(conversation_id))
    and not ((select private.is_group(conversation_id)) and (select private.i_blocked(sender_id)))
  );

-- Groups never pull in someone who blocked you (or whom you blocked).
create or replace function public.create_group_chat(group_title text, member_ids uuid[])
returns uuid language plpgsql security definer set search_path = '' as $$
declare
  me uuid := (select auth.uid());
  conv uuid;
begin
  if me is null then raise exception 'Not signed in'; end if;
  if not private.is_active() then raise exception 'Your account is suspended'; end if;
  if group_title is null or char_length(trim(group_title)) = 0 then
    raise exception 'Group needs a name';
  end if;
  if coalesce(array_length(member_ids, 1), 0) > 255 then raise exception 'Too many members'; end if;

  insert into public.conversations (is_group, title, created_by)
  values (true, left(trim(group_title), 80), me) returning id into conv;

  insert into public.conversation_members (conversation_id, user_id)
  select conv, u.id from public.profiles u
  where (u.id = me or u.id = any (member_ids))
    and not exists (select 1 from public.blocks b
                    where (b.blocker_id = u.id and b.blocked_id = me)
                       or (b.blocker_id = me and b.blocked_id = u.id))
  on conflict do nothing;
  return conv;
end;
$$;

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
  select conv, u.id from public.profiles u
  where u.id = any (member_ids)
    and not exists (select 1 from public.blocks b
                    where (b.blocker_id = u.id and b.blocked_id = me)
                       or (b.blocker_id = me and b.blocked_id = u.id))
  on conflict do nothing;
end;
$$;

-- ------------------------------------------------------------ suspension
alter table public.profiles add column if not exists suspended boolean not null default false;

create or replace function private.is_active()
returns boolean language sql stable security definer set search_path = '' as $$
  select coalesce((select not suspended from public.profiles where id = (select auth.uid())), false);
$$;

create or replace function private.guard_profile_suspended()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if new.suspended is distinct from old.suspended
     and (select auth.uid()) is not null and not private.is_staff() then
    raise exception 'Only moderators can suspend accounts';
  end if;
  return new;
end;
$$;
create trigger guard_profile_suspended
  before update on public.profiles
  for each row execute function private.guard_profile_suspended();

-- Suspended accounts can still read, report and block, but not post, comment, list, share news or message.
drop policy "create own posts" on public.posts;
create policy "create own posts" on public.posts
  for insert to authenticated with check (author_id = (select auth.uid()) and (select private.is_active()));
drop policy "comment as self" on public.comments;
create policy "comment as self" on public.comments
  for insert to authenticated with check (author_id = (select auth.uid()) and (select private.is_active()));
drop policy "members create own announcements" on public.announcements;
create policy "members create own announcements" on public.announcements
  for insert to authenticated with check (author_id = (select auth.uid()) and (select private.is_active()));
drop policy "add own listing" on public.directory_entries;
create policy "add own listing" on public.directory_entries
  for insert to authenticated with check (owner_id = (select auth.uid()) and (select private.is_active()));
drop policy "members send messages" on public.messages;
create policy "members send messages" on public.messages
  for insert to authenticated
  with check (sender_id = (select auth.uid()) and (select private.is_member(conversation_id)) and (select private.is_active()));

create or replace function public.set_suspended(target uuid, value boolean)
returns void language plpgsql security definer set search_path = '' as $$
begin
  if not private.is_staff() then raise exception 'Only moderators can suspend accounts'; end if;
  if target = (select auth.uid()) then raise exception 'You cannot suspend yourself'; end if;
  if exists (select 1 from public.profiles where id = target and role in ('moderator', 'admin')) then
    raise exception 'Moderators and admins cannot be suspended. An admin must change their role first.';
  end if;
  update public.profiles set suspended = value where id = target;
end;
$$;

-- ------------------------------------------------------------ team roles (admins only)
create or replace function public.set_user_role(target uuid, new_role text)
returns void language plpgsql security definer set search_path = '' as $$
begin
  if not private.is_admin() then raise exception 'Only admins can change roles'; end if;
  if new_role not in ('member', 'moderator', 'admin') then raise exception 'Unknown role'; end if;
  if target = (select auth.uid()) and new_role <> 'admin' then
    raise exception 'You cannot remove your own admin role';
  end if;
  update public.profiles set role = new_role, suspended = false where id = target;
end;
$$;

-- ------------------------------------------------------------ report queue
-- Moderators see what was reported, even messages in chats they aren't part of.
create or replace function public.staff_report_queue(include_closed boolean default false)
returns table (
  id uuid, target_type text, target_id uuid, reason text, status text, created_at timestamptz,
  reporter_name text, author_id uuid, author_name text, author_suspended boolean,
  preview text, target_exists boolean, report_count integer
)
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
      end as t_author,
      case r.target_type
        when 'post' then (select p.body from public.posts p where p.id = r.target_id)
        when 'comment' then (select c.body from public.comments c where c.id = r.target_id)
        when 'announcement' then (select a.title || ' — ' || a.body from public.announcements a where a.id = r.target_id)
        when 'directory' then (select d.name || coalesce(' — ' || d.description, '') from public.directory_entries d where d.id = r.target_id)
        when 'message' then (select m.body from public.messages m where m.id = r.target_id)
        when 'profile' then (select coalesce(pr.bio, '') from public.profiles pr where pr.id = r.target_id)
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
end;
$$;

-- remove: delete the reported content and close every open report about it. dismiss: close this report.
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
      else raise exception 'Profiles cannot be removed here. Suspend the account instead.';
    end case;
    update public.reports set status = 'reviewed' where target_id = r.target_id and status = 'open';
  elsif action = 'reviewed' then
    update public.reports set status = 'reviewed' where target_id = r.target_id and status = 'open';
  else
    raise exception 'Unknown action';
  end if;
end;
$$;

revoke execute on function public.set_suspended(uuid, boolean) from public, anon;
revoke execute on function public.set_user_role(uuid, text) from public, anon;
revoke execute on function public.staff_report_queue(boolean) from public, anon;
revoke execute on function public.resolve_report(uuid, text) from public, anon;
grant execute on function public.set_suspended(uuid, boolean) to authenticated;
grant execute on function public.set_user_role(uuid, text) to authenticated;
grant execute on function public.staff_report_queue(boolean) to authenticated;
grant execute on function public.resolve_report(uuid, text) to authenticated;
