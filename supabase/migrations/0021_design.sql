-- Minicoy Connect: how the app looks, changed from the server without a new APK.
-- app_config.design holds plain settings only (colours, short texts, a picture, the order of Home).
-- The app checks every value and ignores what it doesn't understand, so {} is the built-in look.

alter table public.app_config add column if not exists design jsonb not null default '{}'::jsonb;
alter table public.app_config drop constraint if exists app_config_design_shape;
alter table public.app_config add constraint app_config_design_shape
  check (jsonb_typeof(design) = 'object' and pg_column_size(design) <= 16384);

-- Pictures for Home. Everyone can see them; only the owner can add or remove them.
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('design', 'design', true, 3145728, array['image/jpeg', 'image/png', 'image/webp'])
on conflict (id) do nothing;

drop policy if exists "owner adds design pictures" on storage.objects;
create policy "owner adds design pictures" on storage.objects for insert to authenticated
  with check (bucket_id = 'design' and (select public.am_i_owner()));
drop policy if exists "owner sees design pictures" on storage.objects;
create policy "owner sees design pictures" on storage.objects for select to authenticated
  using (bucket_id = 'design' and (select public.am_i_owner()));
drop policy if exists "owner removes design pictures" on storage.objects;
create policy "owner removes design pictures" on storage.objects for delete to authenticated
  using (bucket_id = 'design' and (select public.am_i_owner()));
