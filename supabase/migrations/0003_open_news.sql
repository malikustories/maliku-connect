-- Everyone can share news. Members post, edit and delete their own notices;
-- moderators can edit, pin and delete any. Only moderators can pin.

drop policy "staff create announcements" on public.announcements;
drop policy "staff edit announcements" on public.announcements;
drop policy "staff delete announcements" on public.announcements;

create policy "members create own announcements" on public.announcements
  for insert to authenticated with check (author_id = (select auth.uid()));
create policy "edit own announcements or staff" on public.announcements
  for update to authenticated
  using (author_id = (select auth.uid()) or (select private.is_staff()))
  with check (author_id = (select auth.uid()) or (select private.is_staff()));
create policy "delete own announcements or staff" on public.announcements
  for delete to authenticated
  using (author_id = (select auth.uid()) or (select private.is_staff()));

create or replace function private.guard_announcement_pin()
returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if (tg_op = 'INSERT' and new.pinned)
     or (tg_op = 'UPDATE' and new.pinned is distinct from old.pinned) then
    if (select auth.uid()) is not null and not private.is_staff() then
      raise exception 'Only moderators can pin notices';
    end if;
  end if;
  if tg_op = 'UPDATE' and new.author_id is distinct from old.author_id then
    raise exception 'The author of a notice cannot be changed';
  end if;
  return new;
end;
$$;

create trigger guard_announcement_pin
  before insert or update on public.announcements
  for each row execute function private.guard_announcement_pin();

-- Notices can now be reported like posts.
alter table public.reports drop constraint reports_target_type_check;
alter table public.reports add constraint reports_target_type_check
  check (target_type in ('post', 'comment', 'profile', 'message', 'directory', 'announcement'));
