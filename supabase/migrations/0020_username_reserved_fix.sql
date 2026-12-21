-- Reserved usernames: fix the LIKE wildcard bug and let admin accounts use reserved names.
-- Before, 'maliku_%' treated "_" as "any character", so every name starting "maliku" + more
-- (e.g. malikustories) was refused. Now only a real underscore or dot after the word is reserved.
-- Admin accounts (the owner, an official page) may take reserved names; members may not.
create or replace function private.username_problem(name text, uid uuid) returns text
language plpgsql stable security definer set search_path = '' as $$
declare is_admin boolean;
begin
  if name is null or name !~ '^[a-z0-9][a-z0-9._]{1,18}[a-z0-9]$' or name ~ '[._]{2}' then
    return 'Use 3–20 lowercase letters, numbers, dots or underscores. Start and end with a letter or number.';
  end if;
  select coalesce(p.role = 'admin', false) into is_admin from public.profiles p where p.id = uid;
  if not coalesce(is_admin, false) and (
       name = any (array['admin','administrator','mod','moderator','moderators','minicoy','maliku','minicoyconnect',
         'malikuconnect','support','help','official','staff','system','root','null','undefined','settings','about',
         'news','team','security','lakshadweep','everyone','here','me','you','account','profile','login','signup'])
       or name like 'official%' or name like 'minicoy\_%' escape '\' or name like 'maliku\_%' escape '\'
       or name like 'minicoy.%' or name like 'maliku.%') then
    return 'That username is reserved.';
  end if;
  if exists (select 1 from public.profiles where username = name and id <> uid) then
    return 'That username is taken.';
  end if;
  if exists (select 1 from private.released_usernames r
             where r.username = name and r.user_id <> uid and r.released_at > now() - interval '14 days') then
    return 'That username was used recently. Try another.';
  end if;
  return null;
end $$;
