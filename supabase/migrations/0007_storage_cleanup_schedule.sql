-- Runs the storage cleanup every 5 minutes: queue orphaned uploads, then call the
-- storage-cleanup Edge Function (supabase/functions/storage-cleanup) with a Vault-held token.
create extension if not exists pg_net with schema extensions;
create extension if not exists pg_cron;

do $$
begin
  if not exists (select 1 from vault.secrets where name = 'storage_cleanup_token') then
    perform vault.create_secret(replace(gen_random_uuid()::text || gen_random_uuid()::text, '-', ''), 'storage_cleanup_token',
                                'Auth token for the storage-cleanup Edge Function');
  end if;
end;
$$;

create or replace function public.cleanup_token_ok(token text)
returns boolean language sql stable security definer set search_path = '' as $$
  select coalesce(length(token) >= 32 and token = (
    select decrypted_secret from vault.decrypted_secrets where name = 'storage_cleanup_token'), false);
$$;
revoke execute on function public.cleanup_token_ok(text) from public, anon, authenticated;
grant execute on function public.cleanup_token_ok(text) to service_role;

create or replace function private.run_storage_cleanup()
returns void language plpgsql security definer set search_path = '' as $$
begin
  perform private.queue_orphaned_files();
  if exists (select 1 from private.storage_cleanup where next_try_at <= now() and attempts < 10) then
    perform net.http_post(
      url := 'https://vbupaojaacznzjttcurn.supabase.co/functions/v1/storage-cleanup',
      headers := jsonb_build_object(
        'Content-Type', 'application/json',
        'x-cleanup-token', (select decrypted_secret from vault.decrypted_secrets where name = 'storage_cleanup_token')),
      body := '{}'::jsonb,
      timeout_milliseconds := 30000
    );
  end if;
end;
$$;

select cron.unschedule(jobid) from cron.job where jobname = 'storage-cleanup';
select cron.schedule('storage-cleanup', '*/5 * * * *', $$select private.run_storage_cleanup()$$);
