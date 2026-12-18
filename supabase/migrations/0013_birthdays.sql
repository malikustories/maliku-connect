-- Minicoy Connect Phase 3: date of birth (members must be 16 or older), optional public
-- birthday, and birthday wishes. The date of birth itself is never readable by other members:
-- profiles has column-level SELECT grants and these new columns are not granted.

alter table public.profiles
  add column if not exists birthdate date,
  add column if not exists show_birthday boolean not null default false;

create or replace function private.guard_birthdate()
returns trigger language plpgsql security definer set search_path = '' as $$
declare today date := (now() at time zone 'Asia/Kolkata')::date;
begin
  if new.birthdate is not null and (tg_op = 'INSERT' or new.birthdate is distinct from old.birthdate) then
    if new.birthdate < date '1900-01-01' or new.birthdate > today then
      raise exception 'Please check your date of birth.';
    end if;
    if new.birthdate > (today - interval '16 years')::date then
      raise exception 'You must be 16 or older to use Minicoy Connect.';
    end if;
  end if;
  return new;
end $$;
drop trigger if exists guard_birthdate on public.profiles;
create trigger guard_birthdate before insert or update of birthdate on public.profiles
  for each row execute function private.guard_birthdate();

-- New accounts can bring their date of birth from sign-up; an invalid one is simply left empty
-- (the app asks again before the account can be used).
create or replace function private.handle_new_user()
returns trigger language plpgsql security definer set search_path = '' as $$
declare bd date;
begin
  begin bd := (new.raw_user_meta_data ->> 'birthdate')::date; exception when others then bd := null; end;
  if bd is not null and (bd > ((now() at time zone 'Asia/Kolkata')::date - interval '16 years')::date or bd < date '1900-01-01') then
    bd := null;
  end if;
  begin
    insert into public.profiles (id, full_name, username, birthdate)
    values (new.id, coalesce(left(new.raw_user_meta_data ->> 'full_name', 80), ''),
            nullif(lower(btrim(coalesce(new.raw_user_meta_data ->> 'username', ''), ' @')), ''), bd);
  exception when others then
    insert into public.profiles (id, full_name)
    values (new.id, coalesce(left(new.raw_user_meta_data ->> 'full_name', 80), ''));
  end;
  return new;
end $$;

-- True when this person shows their birthday publicly and it is today (island time).
-- 29 February birthdays are celebrated on 28 February in other years.
create or replace function private.birthday_today(who uuid)
returns boolean language sql stable security definer set search_path = '' as $$
  with d as (select (now() at time zone 'Asia/Kolkata')::date as today)
  select exists (
    select 1 from public.profiles p, d
    where p.id = who and p.birthdate is not null and p.show_birthday and not p.suspended
      and ((extract(month from p.birthdate) = extract(month from d.today) and extract(day from p.birthdate) = extract(day from d.today))
           or (extract(month from p.birthdate) = 2 and extract(day from p.birthdate) = 29
               and extract(month from d.today) = 2 and extract(day from d.today) = 28
               and extract(day from (date_trunc('year', d.today) + interval '2 months' - interval '1 day')) = 28))
  );
$$;

create table if not exists public.birthday_wishes (
  id          bigint generated always as identity primary key,
  from_id     uuid not null default auth.uid() references public.profiles (id) on delete cascade,
  to_id       uuid not null references public.profiles (id) on delete cascade,
  year        int not null default extract(year from (now() at time zone 'Asia/Kolkata'))::int,
  created_at  timestamptz not null default now(),
  unique (from_id, to_id, year),
  check (from_id <> to_id)
);
create index if not exists birthday_wishes_to_idx on public.birthday_wishes (to_id, year);

alter table public.birthday_wishes enable row level security;
drop policy if exists "wish on their birthday" on public.birthday_wishes;
create policy "wish on their birthday" on public.birthday_wishes for insert to authenticated
  with check (from_id = (select auth.uid()) and (select private.is_active())
              and year = extract(year from (now() at time zone 'Asia/Kolkata'))::int
              and private.birthday_today(to_id)
              and not private.blocked_me(to_id) and not private.i_blocked(to_id));
drop policy if exists "see wishes I sent or got" on public.birthday_wishes;
create policy "see wishes I sent or got" on public.birthday_wishes for select to authenticated
  using (from_id = (select auth.uid()) or to_id = (select auth.uid()));
revoke update, delete on public.birthday_wishes from anon, authenticated;

-- Everyone whose public birthday is today, plus me if it's mine (even if private).
create or replace function public.birthdays_today()
returns table (id uuid, full_name text, username text, avatar_url text, village text, is_me boolean, wished_by_me boolean, wishes int)
language sql stable security definer set search_path = '' as $$
  with d as (select (now() at time zone 'Asia/Kolkata')::date as today, extract(year from (now() at time zone 'Asia/Kolkata'))::int as y)
  select p.id, p.full_name, p.username, p.avatar_url, p.village, p.id = (select auth.uid()),
         exists (select 1 from public.birthday_wishes w where w.to_id = p.id and w.from_id = (select auth.uid()) and w.year = d.y),
         (select count(*)::int from public.birthday_wishes w where w.to_id = p.id and w.year = d.y)
  from public.profiles p, d
  where (select auth.uid()) is not null and p.birthdate is not null and not p.suspended
    and (p.show_birthday or p.id = (select auth.uid()))
    and ((extract(month from p.birthdate) = extract(month from d.today) and extract(day from p.birthdate) = extract(day from d.today))
         or (extract(month from p.birthdate) = 2 and extract(day from p.birthdate) = 29
             and extract(month from d.today) = 2 and extract(day from d.today) = 28
             and extract(day from (date_trunc('year', d.today) + interval '2 months' - interval '1 day')) = 28))
    and not private.blocked_me(p.id) and not private.i_blocked(p.id)
  order by (p.id = (select auth.uid())) desc, p.full_name
  limit 100;
$$;
revoke execute on function public.birthdays_today() from public, anon;
grant execute on function public.birthdays_today() to authenticated;

-- Who wished me this year.
create or replace function public.my_birthday_wishes()
returns table (from_id uuid, full_name text, username text, avatar_url text, created_at timestamptz)
language sql stable security definer set search_path = '' as $$
  select w.from_id, p.full_name, p.username, p.avatar_url, w.created_at
  from public.birthday_wishes w join public.profiles p on p.id = w.from_id
  where w.to_id = (select auth.uid()) and w.year = extract(year from (now() at time zone 'Asia/Kolkata'))::int
  order by w.created_at desc;
$$;
revoke execute on function public.my_birthday_wishes() from public, anon;
grant execute on function public.my_birthday_wishes() to authenticated;
