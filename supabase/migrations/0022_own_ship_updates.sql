-- Minicoy Connect: the owner can post ship updates by hand (with photos and PDFs) when something
-- doesn't come through from the LakShip Telegram channel.
--
-- Posts from Telegram keep their post number as id, and the sync continues from the highest one.
-- The owner's posts count down from -1 so they can never move that mark.

create sequence if not exists public.own_ship_update_id increment by -1 maxvalue -1 start with -1;
revoke all on sequence public.own_ship_update_id from public, anon, authenticated;

alter table public.ship_updates add column if not exists source text not null default 'lakship';
alter table public.ship_updates add column if not exists files jsonb not null default '[]'::jsonb; -- [{path, name, kind: image|pdf}]
alter table public.ship_updates add column if not exists notify boolean not null default true;
alter table public.ship_updates drop constraint if exists ship_updates_source_check;
alter table public.ship_updates add constraint ship_updates_source_check check (source in ('lakship', 'owner') and (source = 'owner') = (id < 0));

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('ships', 'ships', true, 15728640, array['image/jpeg', 'image/png', 'image/webp', 'application/pdf'])
on conflict (id) do nothing;
drop policy if exists "owner adds ship files" on storage.objects;
create policy "owner adds ship files" on storage.objects for insert to authenticated
  with check (bucket_id = 'ships' and (select public.am_i_owner()));
drop policy if exists "owner sees ship files" on storage.objects;
create policy "owner sees ship files" on storage.objects for select to authenticated
  using (bucket_id = 'ships' and (select public.am_i_owner()));
drop policy if exists "owner removes ship files" on storage.objects;
create policy "owner removes ship files" on storage.objects for delete to authenticated
  using (bucket_id = 'ships' and (select public.am_i_owner()));

create or replace function public.owner_post_ship_update(body text, files jsonb default '[]'::jsonb, schedule boolean default false, tell_people boolean default true)
returns bigint language plpgsql security definer set search_path = '' as $$
declare f jsonb; clean jsonb := '[]'::jsonb; pdf text; new_id bigint; words text := btrim(coalesce(body, ''));
begin
  if not private.is_owner() then raise exception 'Only the app owner can post ship updates'; end if;
  if char_length(words) not between 3 and 4000 then raise exception 'Write between 3 and 4000 characters'; end if;
  if jsonb_typeof(coalesce(files, '[]'::jsonb)) <> 'array' or jsonb_array_length(coalesce(files, '[]'::jsonb)) > 6 then raise exception 'Up to 6 files'; end if;
  for f in select * from jsonb_array_elements(coalesce(files, '[]'::jsonb)) loop
    if coalesce(f->>'kind', '') not in ('image', 'pdf') then raise exception 'Only photos and PDFs'; end if;
    if not exists (select 1 from storage.objects o where o.bucket_id = 'ships' and o.name = f->>'path') then raise exception 'A file did not finish uploading'; end if;
    clean := clean || jsonb_build_object('path', f->>'path', 'kind', f->>'kind', 'name', left(coalesce(nullif(btrim(f->>'name'), ''), 'File'), 120));
    if f->>'kind' = 'pdf' and pdf is null then pdf := left(coalesce(nullif(btrim(f->>'name'), ''), 'Document'), 120); end if;
  end loop;
  if schedule and pdf is null then raise exception 'A schedule needs a PDF'; end if;
  new_id := nextval('public.own_ship_update_id');
  insert into public.ship_updates (id, posted_at, body, doc_title, is_schedule, mentions_minicoy, source, files, notify)
  values (new_id, now(), words, pdf, schedule, true, 'owner', clean, tell_people);
  return new_id;
end $$;

create or replace function public.owner_delete_ship_update(update_id bigint)
returns void language plpgsql security definer set search_path = '' as $$
begin
  if not private.is_owner() then raise exception 'Only the app owner can delete ship updates'; end if;
  delete from public.ship_updates where id = update_id and source = 'owner';
  if not found then raise exception 'That update is already gone'; end if;
end $$;
revoke all on function public.owner_post_ship_update(text, jsonb, boolean, boolean) from public, anon;
revoke all on function public.owner_delete_ship_update(bigint) from public, anon;
grant execute on function public.owner_post_ship_update(text, jsonb, boolean, boolean) to authenticated;
grant execute on function public.owner_delete_ship_update(bigint) to authenticated;

create or replace function private.push_on_ship() returns trigger language plpgsql security definer set search_path = '' as $$
begin
  if new.mentions_minicoy and new.notify then perform private.push_event('ship', new.id::text); end if;
  return null;
end $$;

-- Files go with their update, also when the 30-day housekeeping removes it.
create or replace function private.cleanup_ship_files() returns trigger language plpgsql security definer set search_path = '' as $$
begin
  perform private.queue_file('ships', f->>'path') from jsonb_array_elements(old.files) f where f->>'path' is not null;
  return null;
end $$;
drop trigger if exists cleanup_ship_files on public.ship_updates;
create trigger cleanup_ship_files after delete on public.ship_updates for each row execute function private.cleanup_ship_files();

-- Uploads that never became part of an update or of the design are swept after a day.
create or replace function private.queue_unused_owner_files() returns void language sql security definer set search_path = '' as $$
  insert into private.storage_cleanup (bucket, path)
  select o.bucket_id, o.name from storage.objects o
  where o.created_at < now() - interval '1 day' and (
    (o.bucket_id = 'ships' and not exists (select 1 from public.ship_updates s, jsonb_array_elements(s.files) f where f->>'path' = o.name))
    or (o.bucket_id = 'design' and not exists (select 1 from public.app_config c where private.public_object_path(c.design #>> '{picture,url}', 'design') = o.name)))
  limit 200
  on conflict (bucket, path) do nothing;
$$;
revoke all on function private.queue_unused_owner_files() from public, anon, authenticated;
select cron.unschedule(jobid) from cron.job where jobname = 'owner-files-sweep';
select cron.schedule('owner-files-sweep', '50 3 * * *', $cron$select private.queue_unused_owner_files()$cron$);
