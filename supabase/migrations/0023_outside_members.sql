-- Minicoy Connect: members outside Minicoy (or with no village yet) can't browse the whole island.
-- Before this, the new chat page listed everybody for them, because it had no village to filter by.

create or replace function private.is_outside() returns boolean language sql stable security definer set search_path = '' as $$
  select coalesce((select p.village is null or p.village = 'Outside Minicoy' from public.profiles p where p.id = (select auth.uid())), true)
$$;
revoke all on function private.is_outside() from public, anon;

-- Who the new chat page offers before anything is typed: my village, or for members outside Minicoy
-- only people they are already connected to.
create or replace function public.chat_people(max_items integer default 40)
returns table (id uuid, full_name text, username text, avatar_url text, village text)
language sql stable security definer set search_path = '' as $$
  select p.id, p.full_name, p.username, p.avatar_url, p.village
  from public.profiles p
  where (select auth.uid()) is not null and p.id <> (select auth.uid()) and p.full_name <> '' and not p.suspended
    and case when (select private.is_outside())
      then exists (select 1 from public.follows f where f.status = 'accepted'
                   and ((f.follower_id = (select auth.uid()) and f.followee_id = p.id) or (f.follower_id = p.id and f.followee_id = (select auth.uid()))))
      else p.village = (select me.village from public.profiles me where me.id = (select auth.uid())) end
    and not exists (select 1 from public.blocks b where (b.blocker_id = (select auth.uid()) and b.blocked_id = p.id)
                                                     or (b.blocker_id = p.id and b.blocked_id = (select auth.uid())))
  order by p.full_name
  limit least(greatest(max_items, 1), 60)
$$;
revoke all on function public.chat_people(integer) from public, anon;
grant execute on function public.chat_people(integer) to authenticated;

-- The same limit in search (at least 3 letters, 10 results) and in suggestions (connections only).
do $$ declare s text; n text; begin
  select pg_get_functiondef('public.search_people(text,integer)'::regprocedure) into s;
  if position('private.is_outside()' in s) = 0 then
    n := replace(s, 'if me is null or length(term) = 0 then return; end if;', 'if me is null or length(term) = 0 then return; end if;
  -- Members outside Minicoy look for someone they know; they can''t page through the island letter by letter.
  if private.is_outside() then
    if length(replace(term, ''\'', '''')) < 3 then return; end if;
    max_items := least(max_items, 10);
  end if;');
    if n = s then raise exception 'search_people not changed'; end if; execute n;
  end if;
  select pg_get_functiondef('public.suggest_people(integer)'::regprocedure) into s;
  if position('private.is_outside()' in s) = 0 then
    n := replace(s, '  from cand c
  order by', '  from cand c
  where not (select private.is_outside()) or c.fm or c.mut > 0
  order by');
    if n = s then raise exception 'suggest_people not changed'; end if; execute n;
  end if;
end $$;
