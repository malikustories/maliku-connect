-- Minicoy Connect: business categories kept on the server, so new ones need no new APK.
-- businesses.kind stays what older apps and the order rules know: anything that takes pickup
-- orders is a 'restaurant' there, everything else a 'shop'. The category decides it.

create table if not exists public.business_categories (
  key          text primary key check (key ~ '^[a-z0-9_]{2,40}$'),
  label        text not null check (char_length(btrim(label)) between 2 and 40),
  grp          text not null check (grp in ('food', 'shops', 'made', 'fresh', 'services', 'travel', 'other')),
  sort         int not null default 500,
  takes_orders boolean not null default false,
  active       boolean not null default true
);
alter table public.business_categories enable row level security;
drop policy if exists "categories readable" on public.business_categories;
create policy "categories readable" on public.business_categories for select to authenticated using (true);
drop policy if exists "owner adds categories" on public.business_categories;
create policy "owner adds categories" on public.business_categories for insert to authenticated with check ((select public.am_i_owner()));
drop policy if exists "owner edits categories" on public.business_categories;
create policy "owner edits categories" on public.business_categories for update to authenticated using ((select public.am_i_owner())) with check ((select public.am_i_owner()));
revoke all on public.business_categories from anon, authenticated;
grant select, insert on public.business_categories to authenticated;
grant update (label, grp, sort, active) on public.business_categories to authenticated;

insert into public.business_categories (key, label, grp, sort, takes_orders) values
  ('restaurant', 'Restaurant or café', 'food', 10, true), ('home_kitchen', 'Home kitchen', 'food', 20, true),
  ('bakery', 'Bakery and sweets', 'food', 30, true), ('juice_snacks', 'Juice and snacks', 'food', 40, true),
  ('grocery', 'Grocery', 'shops', 110, false), ('clothes', 'Clothes and tailoring', 'shops', 120, false),
  ('electronics', 'Mobiles and electronics', 'shops', 130, false), ('hardware', 'Hardware and building', 'shops', 140, false),
  ('stationery', 'Stationery and gifts', 'shops', 150, false), ('medical', 'Medical shop', 'shops', 160, false),
  ('handmade', 'Handmade and crafts', 'made', 210, false), ('tuna_products', 'Tuna products (mas, pickle)', 'made', 220, false),
  ('coconut', 'Coconut products', 'made', 230, false),
  ('fish', 'Fish seller', 'fresh', 310, false), ('vegetables', 'Vegetables and eggs', 'fresh', 320, false),
  ('beauty', 'Beauty and mehndi', 'services', 410, false), ('repairs', 'Repairs (AC, mobile, bike)', 'services', 420, false),
  ('electrician', 'Electrician and plumber', 'services', 430, false), ('photography', 'Photography and events', 'services', 440, false),
  ('tuition', 'Tuition and classes', 'services', 450, false), ('printing', 'Printing and online forms', 'services', 460, false),
  ('auto', 'Auto and bike hire', 'travel', 510, false), ('boat_trips', 'Boat trips', 'travel', 520, false),
  ('homestay', 'Homestay and rooms', 'travel', 530, false),
  ('other', 'Other', 'other', 900, false)
on conflict (key) do nothing;

alter table public.businesses add column if not exists category text references public.business_categories (key) on update cascade;

-- Runs before guard_business (triggers fire in name order) and only settles kind.
create or replace function private.business_kind_from_category() returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if new.category is not null then
    select case when c.takes_orders then 'restaurant' else 'shop' end into new.kind from public.business_categories c where c.key = new.category;
    if new.kind is null then raise exception 'Pick a category'; end if;
    if new.kind <> 'restaurant' then new.accepts_orders := false; end if;
  end if;
  return new;
end $$;
drop trigger if exists category_sets_kind on public.businesses;
create trigger category_sets_kind before insert or update on public.businesses
  for each row execute function private.business_kind_from_category();

-- The first live business a text mentions as "@Its Name", so a tapped announcement can open it.
create or replace function public.first_business_mention(body text) returns uuid language sql stable security definer set search_path = '' as $$
  select b.id from public.businesses b
  where b.status = 'approved' and position('@' || lower(b.name) in lower(body)) > 0
  order by position('@' || lower(b.name) in lower(body)), char_length(b.name) desc, b.verified desc, b.created_at
  limit 1
$$;
revoke all on function public.first_business_mention(text) from public, anon, authenticated;
grant execute on function public.first_business_mention(text) to service_role;
