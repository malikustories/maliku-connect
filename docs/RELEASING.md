# Releasing an update and using remote settings

The app reads one row of settings from Supabase (table `app_config`) every time it opens or
comes back to the front. Change that row and every phone follows. No new APK is needed.

Open it here: Supabase dashboard → Table Editor → `app_config` → edit the single row.
(Or ask Claude to change it.)

## Publish a new version (needs a new APK)

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`, then build the signed release.
2. On GitHub: **maliku-connect → Releases → Draft a new release**.
   - Tag: `v1.13.0` (the version name)
   - Attach the APK, **renamed to exactly `MinicoyConnect.apk`**
   - Click **Publish release**
3. Check the download works: https://github.com/malikustories/maliku-connect/releases/latest/download/MinicoyConnect.apk
4. In `app_config`, set `latest_version_code`, `latest_version_name` and `release_notes`.
   Everyone on an older version sees the "Update available" card.

Always upload the APK **before** step 4. Otherwise people get an update notice for a file
that isn't there yet.

## Settings in `app_config`

| Column | What it does |
|---|---|
| `latest_version_code` / `latest_version_name` | Newest version. Older apps show "Update available" (they can tap Later). |
| `release_notes` | Short "What's new" text shown on the update card. |
| `min_version_code` | Apps **below** this version are blocked until they update. Use only for serious bugs. |
| `apk_url` | Where the Update button downloads from. Normally leave it as is. |
| `banner_text` / `banner_link` | A message on Home for everyone (up to 200 characters), with an optional link. Empty it to remove the banner. |
| `maintenance_message` | When filled, everyone except admins sees "Back soon" with this text. Empty it to reopen the app. |
| `features` | Switches. `{"orders": false}` turns off food ordering. `{}` means everything is on. |

## What needs a new APK, and what doesn't

- **No APK needed:** everything above, all content, database rules and security fixes, and the server functions (notifications, LakShip ships, storage cleanup).
- **APK needed:** new screens, design changes, new features in the app itself.
