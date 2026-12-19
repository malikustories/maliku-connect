-- Minicoy Connect: remote settings read by every copy of the app at start-up and when it
-- comes back to the front. Lets the team announce updates, force an update past a bad
-- version, show a banner, switch on maintenance mode and turn features off, all without
-- a new APK. One row (id = 1). Anyone (even signed out) can read it; only admins can edit.

create table if not exists public.app_config (
  id                   int primary key default 1 check (id = 1),
  latest_version_code  int not null default 1,
  latest_version_name  text not null default '1.0.0',
  min_version_code     int not null default 1,          -- below this the app must update
  apk_url              text not null default 'https://github.com/malikustories/maliku-connect/releases/latest/download/MinicoyConnect.apk',
  release_notes        text,
  banner_text          text check (banner_text is null or char_length(banner_text) <= 200),
  banner_link          text,
  maintenance_message  text check (maintenance_message is null or char_length(maintenance_message) <= 300),
  features             jsonb not null default '{}'::jsonb, -- e.g. {"orders": false} turns food orders off
  updated_at           timestamptz not null default now()
);
insert into public.app_config (id) values (1) on conflict (id) do nothing;

alter table public.app_config enable row level security;
drop policy if exists "anyone reads app config" on public.app_config;
create policy "anyone reads app config" on public.app_config for select to anon, authenticated using (true);
drop policy if exists "admins edit app config" on public.app_config;
create policy "admins edit app config" on public.app_config for update to authenticated
  using ((select private.is_admin())) with check ((select private.is_admin()));
revoke insert, delete on public.app_config from anon, authenticated;
grant select on public.app_config to anon, authenticated;

create or replace function private.touch_app_config() returns trigger language plpgsql set search_path = '' as $$
begin new.updated_at := now(); return new; end $$;
drop trigger if exists touch_app_config on public.app_config;
create trigger touch_app_config before update on public.app_config for each row execute function private.touch_app_config();

-- Start at the version phones already have (1.12.0), so nobody is told to update before the
-- new APK is actually uploaded to GitHub Releases. Raise these after each upload.
update public.app_config set latest_version_code = 15, latest_version_name = '1.12.0', min_version_code = 1 where id = 1;
