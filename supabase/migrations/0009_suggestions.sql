-- Suggested accounts for the home screen. Never includes me, people I follow or asked to follow,
-- or anyone blocked either way. Ranks people who follow me, friends of friends and neighbours first.
create or replace function public.suggest_people(max_items int default 12)
returns table (id uuid, full_name text, username text, avatar_url text, village text, is_private boolean,
               follows_me boolean, mutuals bigint, reason text)
language sql stable security definer set search_path = '' as $$
  with me as (
    select p.id, p.village from public.profiles p where p.id = (select auth.uid())
  ),
  cand as (
    select p.*,
      exists (select 1 from public.follows f where f.follower_id = p.id and f.followee_id = (select id from me) and f.status = 'accepted') as fm,
      (select count(*) from public.follows a join public.follows b on b.follower_id = a.followee_id
         where a.follower_id = (select id from me) and a.status = 'accepted'
           and b.followee_id = p.id and b.status = 'accepted') as mut
    from public.profiles p
    where p.id <> (select id from me)
      and p.full_name <> '' and not p.suspended
      and not exists (select 1 from public.follows f where f.follower_id = (select id from me) and f.followee_id = p.id)
      and not exists (select 1 from public.blocks b where (b.blocker_id = (select id from me) and b.blocked_id = p.id)
                                                    or (b.blocker_id = p.id and b.blocked_id = (select id from me)))
  )
  select c.id, c.full_name, c.username, c.avatar_url, c.village, c.is_private, c.fm, c.mut,
         case when c.fm then 'Follows you'
              when c.mut > 0 then c.mut || ' mutual' || case when c.mut = 1 then '' else 's' end
              when c.village is not null and c.village = (select village from me) then 'From ' || c.village
              else 'New on Maliku' end
  from cand c
  order by (c.fm::int * 5 + least(c.mut, 5) * 2
            + (c.village is not null and c.village = (select village from me))::int * 2
            + (coalesce(c.last_seen_at, c.created_at) > now() - interval '14 days')::int) desc,
           c.created_at desc
  limit least(greatest(max_items, 1), 30);
$$;
revoke execute on function public.suggest_people(int) from public, anon;
grant execute on function public.suggest_people(int) to authenticated;
