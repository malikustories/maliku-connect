-- Applied live as migrations "admin_app_push_fix", "protect_owner_account" and "protect_owner_account_fix".

-- Fire on every update: guard_business can change the status itself (rejected -> pending), which "update of status" misses.
drop trigger if exists push_on_business on public.businesses;
create trigger push_on_business after insert or update on public.businesses
  for each row execute function private.push_on_business();

-- Nobody but the owner can change the owner's role or suspend the owner.
create or replace function public.set_user_role(target uuid, new_role text)
returns void language plpgsql security definer set search_path = '' as $$
begin
  if not private.is_admin() then raise exception 'Only admins can change roles'; end if;
  if new_role not in ('member', 'moderator', 'admin') then raise exception 'Unknown role'; end if;
  if target = (select auth.uid()) and new_role <> 'admin' then
    raise exception 'You cannot remove your own admin role';
  end if;
  if target::text = (select s.value from private.settings s where s.key = 'owner_id') and not private.is_owner() then
    raise exception 'The app owner''s role cannot be changed';
  end if;
  update public.profiles set role = new_role, suspended = false where id = target;
end; $$;

create or replace function public.set_suspended(target uuid, value boolean)
returns void language plpgsql security definer set search_path = '' as $$
begin
  if not private.is_staff() then raise exception 'Only moderators can suspend accounts'; end if;
  if target = (select auth.uid()) then raise exception 'You cannot suspend yourself'; end if;
  if target::text = (select s.value from private.settings s where s.key = 'owner_id') then
    raise exception 'The app owner cannot be suspended';
  end if;
  if exists (select 1 from public.profiles p where p.id = target and p.role in ('moderator', 'admin')) then
    raise exception 'Moderators and admins cannot be suspended. An admin must change their role first.';
  end if;
  update public.profiles set suspended = set_suspended.value where id = target;  -- qualified: "value" is also a settings column
end; $$;
