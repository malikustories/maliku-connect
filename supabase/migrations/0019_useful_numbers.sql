-- Emergency & useful numbers (hospital, police, auto stands, power office...).
-- Everyone signed in can read; only the app owner (Minicoy Admin) can add, edit or delete.
-- Only 112 is seeded: real local numbers are entered by the owner, never guessed.
create table public.useful_numbers (
  id uuid primary key default gen_random_uuid(),
  category text not null check (category in ('emergency','health','police','auto','utilities','travel','other')),
  name text not null check (char_length(btrim(name)) between 2 and 80),
  phone text not null check (phone ~ '^[0-9+ -]{3,20}$'),
  note text check (note is null or char_length(note) <= 160),
  village text,
  sort int not null default 100,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index useful_numbers_cat_idx on public.useful_numbers (category, sort, name);

alter table public.useful_numbers enable row level security;
create policy "Members read useful numbers" on public.useful_numbers for select to authenticated using (true);
create policy "Owner adds useful numbers" on public.useful_numbers for insert to authenticated with check (private.is_owner());
create policy "Owner edits useful numbers" on public.useful_numbers for update to authenticated using (private.is_owner()) with check (private.is_owner());
create policy "Owner deletes useful numbers" on public.useful_numbers for delete to authenticated using (private.is_owner());

create or replace function private.touch_useful_numbers() returns trigger language plpgsql set search_path = '' as $$
begin new.updated_at := now(); return new; end $$;
create trigger useful_numbers_touch before update on public.useful_numbers for each row execute function private.touch_useful_numbers();

revoke all on public.useful_numbers from anon;
grant select, insert, update, delete on public.useful_numbers to authenticated;

insert into public.useful_numbers (category, name, phone, note, sort)
values ('emergency', 'National emergency', '112', 'Police, fire and ambulance anywhere in India', 0);
