# Maliku Connect

A community app for Minicoy (Maliku), Lakshadweep. It's a native Android app in Kotlin and Jetpack Compose, with a Supabase backend.

## What it does
- **Home:** feed of posts, live Minicoy weather and the latest island news.
- **Island:** news and notices, and ship updates from LakShip (unofficial). It also has prayer times with the Hijri and Nakaiy calendars, polls, a blood donor list, and lost & found.
- **Market:** businesses (restaurants, shops, markets) with menus, offers and pickup food orders. It also has buy & sell, today's catch, jobs and the services directory.
- **Chats:** one-to-one and group chats, with photos, voice, files, replies and reactions.
- **Profiles:** usernames, follows, private accounts and birthdays (members must be 18+).
- **Village themes:** each of the 11 villages has its own colours and an animated emblem.
- **Push notifications:** through Firebase Cloud Messaging.

## Project layout
| Path | What |
|---|---|
| `app/` | Android app (`com.minicoy.connect`) |
| `supabase/migrations/` | Database schema, row-level security rules and functions, in the order they were applied |
| `supabase/functions/` | Edge Functions: `storage-cleanup`, `lakship-sync`, `push-send` |
| `design/` | Logo and village emblem sources |
| `docs/` | Setup guides and reports |
| `PLAN.md` | Full build history and decisions |

## Building
You need JDK 21 and the Android SDK (API 37). Then:

1. Create `local.properties`; it's never committed. It needs:
   ```
   sdk.dir=<path to Android SDK>
   supabase.url=<Supabase project URL>
   supabase.key=<Supabase publishable key>
   release.signing=<path to signing .properties file>   # only for release builds
   ```
2. Build a test version:
   ```
   ./gradlew assembleDebug
   ```

## Secrets: never committed
- **Supabase key:** in `local.properties`.
- **Release signing key and its password file:** kept outside the project.
- **Firebase service-account key:** stored only as the Supabase Edge Function secret `FIREBASE_SERVICE_ACCOUNT`.
- `app/google-services.json` holds Firebase client settings. They're public by design, not secret.
