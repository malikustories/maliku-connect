# Minicoy Connect — Project Plan

A native Android community app for the people of Minicoy (Maliku), Lakshadweep.
Working name: **Minicoy Connect** · package `com.minicoy.connect` (both easy to rename before release).

---

## 1. Decisions locked in

| Topic | Decision |
|---|---|
| Platform | Native Android, signed APK (Play Store optional later) |
| Language / UI | **Kotlin + Jetpack Compose + Material 3** |
| Backend | **Supabase**: Postgres, Auth, Storage, Realtime |
| Login | Email + password (Supabase Auth, email confirmation on) |
| UI language | English only (strings kept in `strings.xml` so Malayalam/Mahl can be added later) |
| v1 features | Community feed · Announcements & events · People & services directory · Chat |

## 2. Build environment (checked on this PC, 2026-12-16)

| Item | Status |
|---|---|
| JDK 21 (Microsoft OpenJDK) | ✅ installed, `JAVA_HOME` set |
| Android SDK at `%LOCALAPPDATA%\Android\Sdk` | ✅ platform `android-37`, build-tools 36.0.0 / 37.0.0, platform-tools, cmdline-tools |
| `ANDROID_HOME` env var | ❌ not set: we'll point `local.properties → sdk.dir` at the SDK instead |
| Android Studio | ❌ not installed (optional: we build from the command line with `gradlew`) |
| Gradle | ❌ not global: the project ships its own **Gradle wrapper** |
| adb on PATH | ❌ use `platform-tools\adb.exe` directly to install on a phone |
| git | ✅ installed |
| Free disk on C: | ⚠️ 12.8 GB. Enough, but the Gradle cache takes ~3–4 GB |

**Drive rule: nothing new goes on C:.** Everything lives on D: (75.7 GB free):
- Project code: `D:\MinicoyConnect`
- Gradle downloads and cache: `GRADLE_USER_HOME=D:\AndroidDev\gradle` (set per build, so nothing is written to `C:\Users\...\.gradle`)
- Android user data and emulator files: `ANDROID_USER_HOME=D:\AndroidDev\android`
- Any new SDK packages go into a D: copy of the SDK (`D:\AndroidDev\sdk`). The existing C: SDK is only read and never added to.

Build command: `.\build.ps1` (sets the D: paths, then runs `gradlew assembleDebug`), which writes `app/build/outputs/apk/debug/app-debug.apk`. `.\build.ps1 installDebug` installs on a USB-connected phone.

Toolchain in use: Gradle 9.9.4 · AGP 9.5.3 (built-in Kotlin) · Kotlin 2.5.0 · Compose BOM 2026.12.00 · supabase-kt 3.9.0 · Coil 3.7.0 · compileSdk **37.2** (installed into the D: SDK).

## 3. Tech stack

- **UI:** Jetpack Compose, Material 3, Navigation Compose, Coil (images)
- **Architecture:** MVVM, with screens → ViewModels (StateFlow) → Repositories → Supabase. One `:app` module to start, split into feature packages.
- **DI:** a small manual `AppContainer` (no Hilt: fewer plugins, faster builds)
- **Backend client:** `supabase-kt` (Auth, Postgrest, Storage, Realtime) on Ktor/OkHttp
- **Local:** DataStore (session and settings), plus Room later for offline cache (patchy island internet matters)
- **Images:** compress to ~1080px JPEG before upload to save islanders' mobile data
- **Config:** Supabase URL + publishable key in `local.properties` → `BuildConfig` (never committed)
- **SDK levels:** minSdk 26 (Android 8, covers older phones on the island), compile/target the newest installed platform

## 4. App structure & screens

Bottom navigation (5 tabs, thumb zone):

```
 ┌──────────────────────────────────────────────┐
 │ Feed │ News │ Directory │ Chats │ Profile   │
 └──────────────────────────────────────────────┘
```

| Flow | Screens |
|---|---|
| **Onboarding** | Welcome (lagoon illustration) → Sign up / Log in → Verify email → Profile setup (name, village, photo) → "Welcome to Maliku 🌴" success |
| **Feed** | Post list (village tag, photo, likes, comments) · Create post (FAB) · Post detail + comments · Filter by village |
| **News** | Pinned notices on top · Categories: News, Events, Ship & Helicopter, Utilities (power/water) · Event detail with date card · Admin-only "New announcement" |
| **Directory** | Search with recent and popular items (never a blank screen) · Category grid (Fishing, Shops, Boats, Health, Government, Services…) · Entry detail with **Call** / **WhatsApp** buttons · "Add my service" |
| **Chats** | Conversation list · 1-to-1 chat · Group chats (e.g. per village) · Realtime messages + unread badges |
| **Profile** | My profile, my posts · Edit profile · Settings · Report / block user · Log out |

Every list gets designed **empty, loading, error and success** states.

## 5. Database (Supabase / Postgres)

All tables have **Row Level Security** on.

| Table | Key columns | Who can write |
|---|---|---|
| `profiles` | id (= auth user), full_name, village, bio, avatar_url, role (`member`/`moderator`/`admin`) | the user themself |
| `posts` | id, author_id, body, image_url, village, created_at | any member; edit/delete own |
| `post_likes` | post_id, user_id (PK both) | own likes |
| `comments` | id, post_id, author_id, body, created_at | any member; delete own |
| `announcements` | id, author_id, category, title, body, event_at, pinned, created_at | **admins/moderators only** |
| `directory_entries` | id, owner_id, name, category, village, phone, whatsapp, description, verified | owner; `verified` only by admins |
| `conversations` | id, is_group, title, created_at | members |
| `conversation_members` | conversation_id, user_id, last_read_at | members |
| `messages` | id, conversation_id, sender_id, body, created_at | members of that conversation (Realtime on) |
| `reports` | id, reporter_id, target_type, target_id, reason | any member; read by moderators |
| `blocks` | blocker_id, blocked_id | own |

Storage buckets: `avatars` (public read), `post-images` (public read), owner-only write.

## 6. Design system (from the mobile UI skill)

- **Feel:** warm, calm, trustworthy, "my island", not a generic social app.
- **Color 60/30/10:** 60% soft sand/white base `#FAF7F2` · 30% deep ocean navy `#0B2A3C` for text and dark surfaces · 10% **lagoon** `#0B7F8A` for CTAs (darkened from `#0E9AA7` so white text passes WCAG AA; the light shade is kept for decoration), active tab and key icons. Coral `#F26B5B` only for likes and alerts. Text uses opacity steps: 100% / 80% / 64%.
- **Type:** one family (Plus Jakarta Sans, bundled): max 4 sizes (28 / 20 / 16 / 13) and 2 weights (Regular, SemiBold).
- **Spacing:** 8-point grid (4, 8, 12, 16, 24, 32, 48). Cards use a 16–24dp radius and 16–24dp padding.
- **Shadows:** soft, navy-tinted, low opacity, never harsh gray.
- **Imagery:** real island photos (lagoon, lighthouse, jahaz boats, villages) in one consistent style. User avatars come before initials, and initials before generic icons.
- **Peak moments:** finishing profile setup (welcome animation), first post published (gentle confetti or sparkle), message sent (subtle bounce).
- Tap targets ≥ 48dp, contrast checked (WCAG AA).

## 7. Milestones

| # | Milestone | Done when |
|---|---|---|
| **M0 ✅** | **Setup** (done 2026-12-16) | Compose project skeleton + Gradle wrapper builds `app-debug.apk`; Supabase project created; schema + RLS + buckets applied; theme and bottom nav shell running |
| **M1 ✅** | Auth & profiles (done 2026-12-16) | Sign up, verify email, log in/out, profile setup with village + avatar, session persists |
| **M2 ✅** | Community feed (done 2026-12-16) | Create/list/like/comment posts with photos, pull-to-refresh, pagination, village filter |
| **M3 ✅** | Announcements & events (done 2026-12-16) | Admin posting, categories, pinned items, event date cards |
| **M4 ✅** | Directory (done 2026-12-17) | Categories, search, call/WhatsApp intents, "add my service", admin verification |
| **M5 ✅** | Chat (done 2026-12-17) | 1-to-1 + group chats over Supabase Realtime, unread counts |
| **M6 ✅** | Safety & polish (done 2026-12-17) | Report/block, moderator tools, empty/error states, offline cache, app icon + splash, **signed release APK** |
| Later | Push notifications (FCM), Malayalam/Mahl UI, Play Store listing |

## 8. Open items to confirm

1. Final app name and icon (Minicoy Connect? Maliku? something in Mahl?)
2. ~~Village list~~ Using 11 villages from lakshadweep.gov.in plus New Boduathiri (1977), and an "Outside Minicoy" option. Please check the spellings.
3. Who the first admins/moderators are (to post official announcements)
4. A few real island photos for onboarding and empty states (yours, or ones you have rights to)
5. Push notifications in v1 or later (needs a Firebase project just for FCM)

## 9. Next step: M0 setup

1. Create a Supabase project (free tier) for the app
2. Generate the Android project skeleton + Gradle wrapper, `local.properties` with the SDK path
3. Apply the database schema, RLS policies and storage buckets
4. Build the first debug APK (theme + bottom nav + placeholder screens) and install it on your phone

## 10. M0 results (2026-12-16)

- **Supabase project:** `minicoy-connect` (ref `vbupaojaacznzjttcurn`, Mumbai `ap-south-1`, free tier)
- **Schema:** `supabase/migrations/0001_core_schema.sql` + `0002_storage.sql`, both applied. Security check: only the 2 intended warnings (the chat functions `start_direct_chat` and `create_group_chat`, which signed-in users must call).
- **Make someone an admin:** in the Supabase SQL editor run `update profiles set role = 'admin' where id = '<user id>';`
- **App:** 5-tab shell (Feed, News, Directory, Chats, Profile) with the island theme, designed empty states and a server-status chip on Profile. Debug APK builds in about 1.5 minutes.
- **Not yet checked on a real phone or emulator.**

## 11. M1 results (2026-12-16)

- **Flows built:** Welcome → Sign up / Log in → Confirm email (open email app, resend with a 60s cooldown, "I've confirmed, log in") → Profile setup (photo, name, village chips, bio) → "Welcome to Maliku" celebration → tabs. Also: Forgot password → reset link → choose new password, Edit profile, Log out (with confirmation). The session stays logged in after restart.
- **Deep links:** `minicoy://login-callback` (email confirmed) and `minicoy://login-callback/reset` (password reset), using the PKCE flow.
- **Photos:** resized to 512px JPEG (EXIF rotation fixed) before upload to `avatars/<user id>/`.
- **Server checks passed** (in a rolled-back transaction): profile created on sign-up · can edit own profile · cannot edit others · cannot self-promote to admin · members cannot post announcements · avatar upload only into own folder.
- **Manual step needed (Supabase dashboard):** Authentication → URL Configuration → Redirect URLs → add `minicoy://**`. Without it, confirmation links still confirm the account but open a broken localhost page (the user then taps "I've confirmed, log in"), and **password reset links won't open the app**.
- **Before launch:** Supabase's built-in email sender only allows a few emails per hour. Set up custom SMTP (e.g. Resend or Brevo) in M6.
- **Not yet tested on a real phone.**

## 12. M2 results (2026-12-16)

- **Feed tab:** "Maliku today" with a village filter row (All villages + 12 options), pull-to-refresh, 20 posts per page loaded as you scroll, "You're all caught up" at the end, a friendly empty state per village, and a "New post" button that shrinks while you scroll.
- **Post card:** author photo/name, village and time ("5m", "3h", "12 Dec"), text (6 lines in the list, full in detail), 4:3 photo, coral heart with a bounce on like, comment count, and a ⋯ menu (Delete for the author and moderators, Report for everyone, with a reason picker).
- **New post:** text up to 4000 characters, optional photo (shrunk to 1080px), tagged with your village. The post appears at the top of the feed at once.
- **Post detail:** full post, comments with photos and times, write a comment, delete your own (moderators can delete any). Likes and comment counts stay in sync with the feed.
- **Server checks passed** (16, rolled back): can't post as someone else · counts and `liked_by_me` correct · double-like ignored · village filter works · others can't delete your post · reports only visible to moderators · blocking hides that person's posts · moderators can delete any post (likes and comments go with it).
- **Not yet tested on a real phone.**

## 13. M3 results (2026-12-16)

- **News tab:** "Island news" with colour-coded category filters: All · News (lagoon) · Events (amber) · Ship & helicopter (sea blue) · Power & water (brick). Sections: **Coming up** (a sideways row of the next 10 events with calendar-page date blocks), **Pinned**, then **Latest** (20 per page, loads as you scroll). Pull-to-refresh. Empty states differ for members and staff.
- **Notice detail:** category badge, title, author and time, event date card with **Add to calendar** (opens the phone's calendar app, no permission needed), full text, and **Share** (WhatsApp etc., formatted with 📢 and the date). Staff also get Pin/Unpin, Edit and Delete (with confirmation).
- **New/Edit notice (staff only):** category buttons with example titles per category, title (120), details (4000), date and time pickers (date required for Events, optional otherwise), a "Pin to the top" switch. Times use the phone's time zone.
- **Server checks passed** (13, rolled back): moderators can post · invalid categories rejected · members can read but cannot post, pin, edit or delete · admins can edit, pin, clear the date and delete anyone's notice · staff can't post under someone else's name.
- **To see the staff buttons,** make yourself admin in the Supabase SQL editor: `update profiles set role = 'admin' where id = '<your user id>';` (then log out and back in, or restart the app).
- **Not yet tested on a real phone.**

## 14. M4 results (2026-12-17)

- **Directory tab:** title, "People and services on Maliku", and a rounded search box. Search runs on the phone across name, description, village, category, phone and who listed it; the whole directory (up to 1,000 listings) is loaded once, so results are instant and work on a weak signal. Pull to refresh.
- **Never a blank screen:** with no search, it shows recent searches (kept on the phone only, last 6, with Clear), **Your listings**, a **Browse** grid of 9 colour-coded categories with counts (Fishing, Shops, Boats, Health, Government, Education, Food, Repairs, Other), and **Recently added**. No results gives a friendly message and a "List my service" button.
- **Listing cards** have a one-tap call button. Verified listings show a tick and sort first.
- **Listing page:** big category icon, name, category and Verified badge, village/phone/WhatsApp, About, who listed it, and a "not yet verified, check before paying" note. **Call** and **WhatsApp** buttons at the bottom (thumb zone). Call opens the dialer (no permission needed); WhatsApp opens wa.me and adds +91 to 10-digit numbers. Share sends the contact as text. Menu: Mark as verified (staff), Delete (owner/staff), Report (others).
- **List my service:** name (pre-filled with yours), category, village (pre-filled), phone, "WhatsApp on this number" switch or a separate WhatsApp number, About (500). Needs a name, a category and at least one valid number.
- **Server checks passed** (15, rolled back): the lister owns the listing · nobody can verify their own listing (on create or edit) · bad categories rejected · can't list as someone else or hand a listing to someone else · others can read but not edit or delete · reports on listings reach moderators · moderators can verify and delete.
- **Not yet tested on a real phone.**

## 15. M5 results (2026-12-17)

**News is now open to everyone** (user decision, 2026-12-17). Any member can share news in any category and edit or delete their own notices; moderators can edit, pin and delete any. Only moderators can pin. Notices can be reported. The button says "Share news", and members see a reminder to share only news they know is true. Migration `0003_open_news.sql`.

**Chat (M5):**
- **Chats tab:** list of chats, newest first, with avatar (group icon for groups), last message ("You: …" for yours), time and an unread count. The header shows total unread, and the **Chats tab has a live unread badge** on every tab. Pull to refresh; it also catches up whenever the app comes back to the foreground.
- **New chat:** people picker starts with "People in <your village>" and searches everyone by name (blocked people hidden). Tapping a person opens the existing 1-to-1 chat or starts one. "New group" switches to multi-select with chips, a group name and "Create group with N".
- **Conversation:** realtime messages (Supabase Realtime, same row-level security as the database), bubbles with day separators ("Today", "Yesterday"), sender names in groups, grouped timestamps, and older messages loading as you scroll up. Sending is instant (shows a clock until the server confirms; on failure the text goes back into the box). A new chat offers quick replies: "Assalamu alaikum 👋", "Is it available today?", "What's the price?", "Thank you!". Long-press a message to copy it, delete your own, or report someone else's.
- **Menus:** 1-to-1: Block/Unblock (with confirmation) and Report. Group: members list, Add people (creator only), Leave group.
- **Directory link:** listing pages have a **Message** button that opens a chat with whoever listed it.
- **Server:** `my_conversations()` builds the list in one call; an empty chat someone opens with you stays hidden until they write. `mark_conversation_read()` uses the server clock. Blocking closes a 1-to-1 chat both ways. Group creators can add people. Senders can delete their own messages. Message times are set by the server. Migration `0004_chat_helpers.sql`.
- **Server checks passed:** News 12/12; chat 27/27 (direct chat reuse, no chat with yourself, hidden empty chats, unread counts and read marking, no sending as someone else, outsiders can't read/see/send, group create/add (creator only)/leave, delete only your own messages, blocking stops 1-to-1 messages and new chats but not groups).
- **Known limits (for M6):** no push notifications, so messages only arrive live while the app is open (the list catches up when it reopens). Anyone can add anyone to a new group, even someone who blocked them; M6 should respect blocks there. Supabase's "leaked password protection" is off (dashboard setting).
- **Not yet tested on a real phone,** including realtime between two phones.

## 16. M6 results (2026-12-17)

**Safety (enforced on the server, migration `0005_safety_moderation.sql`):**
- **Blocking** now hides that person's posts, comments, news, listings and group messages (live chat too, because Realtime uses the same rules). 1-to-1 chats keep their history but no new messages either way. New groups and "Add people" skip anyone who blocked you or whom you blocked.
- Block from a post's ⋯ menu (feed and post page), or from a chat. **Profile → Blocked people** lists them with Unblock.
- Comments can be reported (flag button on other people's comments).
- **Suspension:** moderators can suspend an account. Suspended people can still read, report and block, but can't post, comment, share news, list services, message or start groups. Their Profile shows a "Your account is suspended" notice. Staff can't be suspended (an admin must change their role first).
- Clearer errors: server messages like "Chat not available" now reach the screen; permission refusals say "You can't do that. If your account was suspended, please contact a moderator."

**Moderator tools (Profile → Moderation, staff only):**
- **Reports queue:** type (Post, Comment, News, Listing, Chat message, Person), reason, a preview of the reported content (moderators can see a reported chat message even if they're not in that chat), who wrote it, who reported it, and how many reports it has. Actions: **Remove** (deletes it and closes all its reports), **Dismiss**, **Mark reviewed** (people), **Suspend/Unsuspend author**, **Open** (posts, news, listings). Toggle to show closed reports. "All clear 🌴" when empty.
- **Team tab (admins only):** current moderators and admins; search anyone and set Member / Moderator / Admin. Admins can't remove their own admin role.

**Offline:** feed (all villages), news, directory and the chat list are saved on the phone after each load and shown instantly next time, with a "No connection. Showing what was saved." banner when offline. The saved copy is deleted on log-out.

**Polish:** launch screen (lagoon icon on sand) that stays until the session is known, so there's no flash of the login page; themed (monochrome) icon on Android 13+; version **1.0.0**.

**Release APK:** `D:\\MinicoyConnect\\release\\MinicoyConnect-1.0.0.apk`, 4.2 MB (debug was 27 MB), signature verified (APK Signature Scheme v2), serializers confirmed present after R8. Rebuild with `.\\build.ps1 assembleRelease` (R8 takes ~13 minutes on this PC). A phone with a debug build installed must uninstall it first (different signing key).

**Release signing:** keystore at `D:\AndroidDev\keys\minicoy-release.jks` (alias `minicoy`, valid ~27 years), password in `minicoy-release.properties` next to it. Both are outside the project, so they're never committed. `local.properties` points to them. **Back up D:\AndroidDev\keys**: without it you can never publish an update. R8 shrinking is on for release.

**Server checks passed:** safety 21/21 (blocking hides content everywhere incl. group messages, groups skip blocked people, members can't see the report queue, suspend anyone or set their own suspended flag, moderators see message previews, can suspend members but not staff and can't change roles, suspended accounts blocked from all 6 kinds of creating but can read and report, Remove deletes the content and closes reports, admins can promote but not demote themselves).

**Still open (needs you):**
1. **Push notifications** need a Firebase project (free); then chat messages and news can alert phones.
2. **Custom email sender** (Resend or Brevo, free tiers) in Supabase → Authentication → SMTP, before more than a handful of people sign up.
3. **Redirect URL** `minicoy://**` in Supabase → Authentication → URL Configuration.
4. **Leaked password protection** in Supabase → Authentication (may need a paid plan).
5. Make yourself admin (SQL editor): `update profiles set role = 'admin' where id = '<your user id>';`
6. Testing on real phones (none of the app has run on a device yet). An emulator here would need Windows' hypervisor turned on (Windows Features → Windows Hypervisor Platform, then restart).

## 17. Design pass: motion, live weather, logo, dark theme (2026-12-17, v1.1.0)

**Sources:** the user's two design files, unpacked in `D:\AndroidDev\tmp\design-src` and ported to Compose (no WebView):
- *Navigation Tab Menu Vol. 1* → `ui/motion/SpotlightNavBar.kt`: floating deep-ocean pill. The selected tab gets an aqua lamp bar, a beam that unfolds (850 ms) and one laser-scan sweep (1150 ms), all on the design's `cubic-bezier(.16,1,.3,1)`. Tapping the active tab replays the scan. The label rises into the spotlight under the active icon (the design is icon-only; labels kept for clarity). The unread chats count shows as a coral badge.
- *Animated Weather Card* → `ui/weather/SkyScene.kt` + `WeatherViews.kt`, now **live for Minicoy** (Open-Meteo forecast + marine APIs, free, no key; lat 8.2833, lon 73.05; refreshed every 10 min; last reading kept offline):
  - Everything from the card: sky gradients that blend over 1.2 s, the sun with counter-rotating rays, breathing glow and lens flare; moon with craters, 70 twinkling stars and a shooting star; three drifting clouds; rain with depth that splashes and ripples on the glass panel; lightning with branches and a flash; text "rise" swaps; temperature count-up; sliding segmented indicator.
  - Added an overcast palette and haze for Minicoy's grey days.
  - The card's demo switch (Sunny/Rainy/Snowy/Storm) became **Air / Sea / Sun**: humidity, wind and feels-like; waves, period and sea temperature; sunrise, sunset and UV.
  - Compact version at the top of the Feed; tap for the full card.
- **Logo:** the user's lighthouse/palms/moon art (`design/logo-source.webp`). Cut out to `design/logo-1024.png`, then used as:
  - the adaptive launcher icon (teal `#0C747E` background) and the themed icon (moon, lighthouse, birds, water shine);
  - the system splash on deep ocean `#062330`.
- **Animated splash intro** (`ui/splash/SplashIntro.kt`):
  - The logo springs up from the system splash size, with water ripples and drifting plankton light.
  - On the logo itself: the lighthouse beam sweeps in 3D and flashes when it faces you; gulls flap across; the moon breathes; glitter moves on the water; a gloss sweep passes over.
  - Then the name types in. It waits until the session is known, then zooms into the app.
  - Lasts about 2.8 s on first launch and 1.7 s after that. Skipped when the activity is recreated.
- **Motion system** (`ui/motion/Motion.kt`):
  - shared easings from both files;
  - rise-in with blur (Android 12+) and card-in;
  - list rows that rise once, staggered;
  - press squash on cards;
  - kinetic letter-by-letter titles;
  - shimmer skeletons instead of spinners;
  - screen transitions (tabs cross-fade and scale, details slide, weather zooms);
  - like burst with rolling count.

  Ambient motion stops when the phone's "Remove animations" setting is on.
- **Tab headers** (`WaveHeader`) for News, Directory, Chats and Profile: navy-to-accent ocean cards with rolling waves, rising bubbles and a breathing glow.
- **Welcome screen:** the live Minicoy sky with the floating logo and the sea rolling into the page.
- **Dark theme** "night lagoon" (`ui/theme`): Profile → Appearance: Same as phone / Light / Dark. Saved on the phone, and status-bar icons follow it.
- **Line icons** (`ui/motion/LineIcons.kt`) are built from the designs' own SVG paths, so the tab bar and weather icons share one stroke style.

**Not verified:** none of this has been seen running on a device or emulator yet.

## 18. UI upgrade: premium polish, theme reveal, living icons (2026-12-17, v1.2.0)
- Shared design pieces: `ui/components/IslandUi.kt` (islandCard, IslandChip, TopBarButton, SectionHeader, IslandFab), `Spacing` tokens, `Color.adaptive()` for category colours in dark mode.
- Theme switch: `ThemeToggle` + `ThemeRevealHost` — the new theme spreads in a circle from the exact tap point; rapid taps restart cleanly.
- Living icons: `AnimatedIcon` + `IconMotion` (Megaphone, Confetti, Awning, Bubble, Float, …) on nav tabs, News/Directory categories, headers and empty states. One shared ~30 fps `IdleClock` that only ticks while the app is resumed; reduced-motion setting freezes them.
- Skeletons replace spinners; press feedback on cards/buttons; readable width cap (720dp) on tablets/landscape; 3-column directory grid ≥600dp.

## 19. Messaging v2 (2026-12-17, v1.2.0)
Database: migrations `0006_messaging_v2.sql`, `0007_storage_cleanup_schedule.sql`; Edge Function `storage-cleanup`.
- **Unsend for everyone** deletes the row (sender or staff). **Delete for me** → `message_hidden`. **Clear chat** → `chat_settings.cleared_at`. **Delete chat** = clear + hide; it reappears when someone writes.
- Messages nobody can still see are purged; chats with no members are deleted.
- **Edit** within 24h (own, not forwarded), shows "edited". **Replies** (swipe or menu, tap quote to jump), **reactions** (6 quick emoji, one per person), **forward** (to up to 10 chats; files are copied), **copy**.
- Chat list: **search**, filters All/Unread/Groups/Archived, **pin** (max 3), **archive**, **mute** (8h / 1 week / always), **mark unread**.
- **Typing** (private broadcast `chat:<id>`), **online** (private presence `presence:online`), **last seen** (`profiles.last_seen_at`, every 60s), **read receipts** (✓ sent, ✓✓ read, from members' `last_read_at`).
- **Media**: photos (compressed 1600px), videos, documents (≤25 MB) and voice notes (AAC) in private bucket `chat-media` at `<chat>/<sender>/<uuid>`; opened with 1-hour signed links. Videos/docs open in another app; no in-app video player or thumbnails.
- **Groups**: admin/member roles, rename, description, only-admins-send, only-admins-edit, add/remove, make/dismiss admin, at least one admin always kept. Fixes the old bug where someone who left could still add people.
- **Search** inside a chat (highlights, jumps to the message).
- **Storage cleanup**: deleting a message, post image or avatar queues the file; pg_cron calls the Edge Function every 5 minutes, which deletes it with retries and backoff (max 10 tries). A daily sweep also queues files nothing refers to after 24h.
- Fixed: paging skipped same-timestamp messages; deleted messages lingered on other phones.
- Database rules test (2026-12-17, rolled back, as the 3 real accounts): 33 checks pass — edit/unsend/react only as yourself, delete-for-me and clear/delete chat affect only you, outsiders (even app staff) cannot read, react or upload, group admin rules hold, last admin leaving promotes someone, unsent files are queued for deletion. App staff may remove any message (by design).
- Not done: push notifications (mute only affects the in-app badge), video thumbnails. Not tested on a real device.

## 20. Social platform (2026-12-17, v1.3.0)

**Database:** migration `0008_social_platform.sql`, applied live.

- **Usernames**
  - Unique and reserved-word aware.
  - Picking the first one is free. After a change, the next one waits 30 days.
  - A released name is held for 14 days.
- **Follows:** public and private accounts, with requests for private ones.
- **Saves, comment replies and comment likes**
- **New views:** `comments_feed`, plus `posts_feed` with `author_username` and `saved_by_me`.
- **Profile functions:** `profile_card`, `search_people`, `my_activity`, `delete_my_account`.
- **Privacy**
  - Other people's role, suspension and privacy settings can't be read (column grants).
  - Own profile comes from `my_profile()`; staff use `staff_people()`.
- **Notices:** an `official` flag on announcements, set by the server.
- **Per-user hourly rate limits**
- **Chat:** an "Only people I follow can message me" option.
- **Cleanup:** cover photos are included in storage cleanup.
- **Realtime:** post_likes, comments and follows.

**App**

- **Sign-up and sign-in**
  - Sign-up asks for an @username with a live availability check.
  - The email has a 6-digit code to type in, and the link still works.
  - Resend has a cooldown.
  - Signing up with an existing email shows a clear message.
  - Password reset by code.
  - Change password, log out everywhere, delete account.
- **Profile tab (redesigned)**
  - Cover, avatar, name, @username, village, joined date and bio.
  - Posts, followers and following counts.
  - Edit and share buttons.
  - Posts as a grid or a list.
  - A ☰ menu: Settings and privacy, Activity, Saved, Follow requests, Find people, Moderation (staff only), Help, Log out.
  - Email and role are no longer shown on the profile.
- **Public profiles:** follow / requested / follow back, message (if allowed), share, report, block.
- **Lists and screens**
  - Followers, following, likers and people search.
  - Follow requests, Activity, Saved.
  - Settings, Privacy, Account, Help.
- **Feed and posts**
  - Tap an author to open their profile; @username on post cards.
  - Save, share, and "Liked by N people".
  - Like and comment counts update live.
  - Comment replies (one level) and comment likes.
- **News:** Official or Community badge.
- **@usernames elsewhere:** news, directory and chat pickers.
- **Chats:** the 1:1 chat header opens the person's profile.
- **Existing users:** asked to pick a username the next time they open the app.
- **Profile refresh:** re-read when the app returns to the front (fixes role and suspension changes showing late).

**Tests:** a rolled-back database rules test as the 3 real accounts. All 33 checks passed, plus check 09b. Check 09 originally expected the first change to be blocked; picking a username is free by design.

**Manual setup:** see `docs/Email-and-Auth-Setup.md` (SMTP, code templates, redirect URL, leaked-password protection).

**Not done:**
- Push notifications.
- Web profile links.
- @mention autocomplete.
- Not tested on a real device.

## 21. Feedback fixes (2026-12-17, v1.4.0)

- **Black text in dark mode:** some screens weren't wrapped in a Material Surface, so text with no colour set defaulted to black. The app root is now wrapped in one, which fixes the sign-in, sign-up and welcome headings and any other unstyled text.
- **Sign-in screens:**
  - The welcome screen and every sign-in form now open on the live Minicoy sky.
  - On top of the sky: the lighthouse beam sweeps, gulls glide, the logo floats and three layers of sea roll.
  - The title words rise in one by one, then the fields.
  - The hero is 230dp on the forms, and the forms still scroll above the keyboard.
- **Home screen:**
  - **Latest on the island:** a strip of the 8 newest notices, with pinned ones first. It updates live when a notice changes.
  - **Suggested for you:** a strip of up to 12 people, using the new `suggest_people` function (migration `0009_suggestions`).
    - Ranking: people who follow you, then mutual follows, then your village, then recently active.
    - Never shown: you, anyone you already follow or asked to follow, blocked people, suspended accounts.
    - Each card has Follow, Message and Hide.
  - **Village filter:** the sideways chip row is replaced by one "All villages ▾" button that opens a sheet showing every village at once.
  - **Messages shortcut:** a new icon in the header.
- **App colour:** Settings → Display → App colour offers six accents: Lagoon, Ocean, Palm, Coral, Sunset and Orchid.
  - Each has a deeper shade for light mode (white text passes AA) and a brighter one for the Night Lagoon theme.
  - The choice is saved on the phone and applies at once to buttons, links, selected tabs, the wave headers and the sign-in sea.
- **Messaging:**
  - A rolled-back server test passed: start a chat, send, list, mark read.
  - Server logs from the user's session show chats opened with no failed sends.
  - Messaging is now reachable from the home header, suggestion cards and profiles.

## 22. Phase 1: fixes, design and flows (2026-12-18, v1.5.0)

Audit: `docs/Upgrade-Plan-Phase0-Audit.md`. Tested over USB on the user's phone (OnePlus CPH2613, Android 16): no app errors; 2.25% janky frames; 95% of frames in 13 ms or less.

- **Tabs:** renamed to Home · Island · Market · Chats · Profile. Island holds News; Market holds the Directory. Phase 2 features will join these two tabs.
- **Home**
  - A ＋ Create button in the header opens a sheet with Post and Share news.
  - The "New post" button is always visible, including on an empty feed.
  - Account suggestions are removed at the user's request. The server function `suggest_people` is left in place but unused.
- **Colours:** the tab bar lamp, beam and icon accents follow the chosen app colour. Market and Chats headers no longer hard-code their own colours.
- **Cut-off text:**
  - Header subtitles can use 2 lines.
  - The weather unit is drawn smaller ("9 km/h" fits).
- **Empty states:** one `EmptyState` component is used everywhere: Moderation (replaces the 🌴 emoji), every people/saved/activity list (through `EmptyNote`) and Profile.
  - Profile's empty state gets a "Create a post" button.
- **Profile:** an "Add a profile photo" prompt shows when there is no photo.
- **Chats header:** the decorative bubble is removed, leaving one "New group" button.
- **Island categories:** wrap onto rows (no sideways scrolling).
- **Settings:** the App colour icon now sits in the same tinted square as the other rows.
- **Malayalam and Thaana**
  - Every text style uses `TextDirection.Content`, so Thaana aligns right-to-left automatically.
  - Line height is no longer trimmed, so tall Malayalam letters keep their room.
  - The letters come from the phone's built-in Noto fonts: verified on the device (NotoSansMalayalam-VF, NotoSansThaana). No fonts are bundled.
  - Not yet tested with real Malayalam or Thaana text.
- **Back gesture:** predictive back is enabled (`enableOnBackInvokedCallback`).
- **Pull-to-refresh:** added to post detail and all profile screens. Feed, Island, Market, Chats, Moderation and people lists already had it.

## 23. Phase 2A: businesses, offers and pickup orders (2026-12-18, v1.6.0)

**Database:** migration `0010_market.sql` is applied live.
- **New tables:** businesses, business_items, offers, orders and order_items, plus a public `market` photo bucket. Each user can upload only into their own folder.
- **Businesses:** kind (restaurant, shop or market), name, village, about, phone, WhatsApp, opening and closing time, closed days, up to 6 photos, "accepts orders" and verified.
- **Who can change what:**
  - Only staff can set "verified", and the owner can't be changed.
  - Each person can have up to 5 businesses, each business up to 300 items, and each business up to 20 offers a day.
- **Offers:** they must end within 90 days and hide once they've ended. Housekeeping (pg_cron `market-housekeeping`, daily) deletes them 30 days after they end, and the photo cleanup queues their photos.
- **Orders:**
  - Read-only to the app. They're written only through `place_order` (prices are calculated on the server from the live menu, and sold-out items are refused) and `set_order_status`.
  - Status flow: placed → accepted → ready → collected. The restaurant can reject while the order is placed or accepted; the customer can cancel while it's placed.
  - Orders are visible only to the customer and the restaurant owner, not even to admins.
  - Limits: 10 orders an hour per customer, 3 open orders per restaurant per customer, and no ordering from your own restaurant.
  - Every order gets a 4-digit pickup code. Finished orders are kept 180 days.
- **Photos:** deleting a business, item or offer, or swapping its photo, queues the old photo for deletion. The daily orphan sweep also covers the `market` bucket.
- **Moderation:** reports now accept the types business, business_item and offer, and `staff_report_queue` and `resolve_report` handle them.
- **Realtime:** the publication now includes `orders`.

**Rules test:** a rolled-back test as the 3 real accounts. All 24 checks passed.

**App** (`ui/market/`, `data/MarketRepository.kt`, `data/model/Market.kt`)
- **Market tab:** strips for Offers, Eat and Shops & markets, an "Add your business" card, then the existing Services directory. "See all" opens full lists.
- **Business page**
  - What everyone sees:
    - A photo pager.
    - The verified tick.
    - Open now / Closed, worked out from the hours in island time.
    - The hours, a description, and the owner's name, which links to their profile.
    - Call and WhatsApp buttons.
    - Offers, and the menu or products grouped by section.
  - Customers can order by adding items with the stepper, which brings up the cart bar. Checkout takes an optional note and states pickup and cash.
  - The owner gets Edit, Orders, a "Taking orders" switch, Add offer and Add item. Tapping an item opens Edit / Sold out / Delete.
  - The ⋯ menu has Share and Report. Staff also get Verify, and the owner and staff get Delete.
- **Editors:** business (type, village, hours with time pickers, closed days, up to 6 photos with a cover choice), item (photo, price, unit, section with quick picks) and offer (photo, tag, end date).
  - A photo uploaded and then abandoned is deleted straight away.
- **Order screen:** live status updates, plus a 30-second fallback check. It shows the pickup code, a 4-step timeline, items and total, and a call button.
  - The customer can cancel while the order is placed.
  - The owner gets Accept, Reject (with a reason), Ready and Collected.
- **Profile ☰ → My orders and My business.** My business shows a "N new" badge per restaurant. The restaurant's orders inbox has New, Preparing and Done tabs.
- **Not yet:** push notifications, so customers and owners only see changes while the app is open.

## 24. Phase 2B: ships, prayer times, polls and blood donors (2026-12-18, v1.7.0)

**Database:** migration `0011_island.sql` is applied live.
- **`ship_updates`:** written only by the server; everyone can read it.
- **Polls:**
  - `polls` takes 2–4 different options and runs for up to 30 days. Each person can create 5 polls an hour.
  - `poll_votes` gives one vote per person, cast only while the poll is open. Votes are secret: each person can read only their own.
  - `poll_feed()` returns each poll's totals and my own vote.
- **`blood_donors`:** opt-in, one card per person. A hidden card is visible only to its owner, and each person can edit or delete only their own.
- **Moderation:** polls can be reported and removed by staff.
- **Housekeeping (pg_cron `island-housekeeping`, daily):** ship posts are kept 30 days, and polls are deleted 90 days after they end.

**LakShip reader:** the Edge Function `lakship-sync` (`supabase/functions/lakship-sync`), run by pg_cron `lakship-sync` every 10 minutes.
- It reads the public preview at https://t.me/s/lakport: 20 posts per page, 4 pages per run, 10 pages on the first run.
- It keeps posts that mention MCY, Minicoy or Maliku, plus schedule PDFs (posts whose file title contains "schedule").
- Auth uses the same Vault token as the storage cleanup.
- First run: 13 posts from the last 3 days (12 about Minicoy, 1 schedule PDF).
- Volume: the channel posts about 70 times a day, of which about 4 mention Minicoy.
- Limits:
  - The app shows the label "Source: LakShip (unofficial). Confirm times at the port."
  - PDFs open in Telegram, because the preview page doesn't give direct file links.
  - Telegram could change or block the preview page.

**Prayer times:**
- Worked out on the phone (`data/PrayerTimes.kt`) with the PrayTimes formulas for 8.2833 N, 73.05 E in IST.
- Calculation:
  - Methods: Karachi (default), MWL, ISNA, Egypt and Umm al-Qura.
  - Asr: Shafi'i (default) or Hanafi.
  - Each prayer can be adjusted by ±30 minutes to match the local mosque.
  - Checked: 18 Dec gives Fajr 5:30, Sunrise 6:45, Dhuhr 12:35, Asr 3:55, Maghrib 6:24, Isha 7:39.
- Reminders (`data/PrayerReminders.kt`):
  - A single AlarmManager alarm is set for the next chosen prayer, and each one sets the next.
  - Alarms are re-armed after a reboot, a clock or time-zone change, an app update, and every time the app is opened.
  - They can fire on time, or 5, 10 or 15 minutes before.
  - Permissions: POST_NOTIFICATIONS, plus SCHEDULE_EXACT_ALARM (the user grants it in settings; without it reminders can be a few minutes late). USE_EXACT_ALARM is avoided because Play restricts it.

**App:**
- **Island tab:** 4 tiles (Ships, Prayer times, Polls, Blood donors) with live subtitles: when ships were last updated, the next prayer with a countdown, open polls and the donor count. News follows below.
- **Ships:**
  - The unofficial-source banner and a "Latest schedule PDF" card.
  - Filters: All, Minicoy updates and Schedules.
  - Each post shows the time in IST and its original text, with a link to Telegram.
- **Prayer:**
  - A next-prayer card, today's times, and buttons to step to other days.
  - A bell on each prayer turns its reminder on or off.
  - The ⚙ sheet holds the method, Asr rule, reminder timing and per-prayer adjustments.
  - The app asks for notification permission, and shows an "Allow on-time reminders" prompt if exact alarms are off.
- **Polls:**
  - Create one with 2–4 options, a length of 1 day to 2 weeks, and an optional village.
  - Tap an option to vote. The animated result bars show after you vote, after the poll ends, or to the poll's author.
  - The ⋯ menu offers delete (author or staff) and report.
- **Blood donors:**
  - "Become a donor" card: blood group, village, phone, note, "gave in the last 3 months", and a Show me switch. Donors can also remove their card completely.
  - Filter by group, with a count on each. Donors from your own village are listed first.
  - Call and WhatsApp buttons.

**Rules test:** a rolled-back test as the 3 real accounts. All 21 checks passed. 2 failed on the first run because of mistakes in the test itself, and passed on the corrected re-run.

**Not done:** push notifications for ships, which need Firebase. Ship updates show in the app only.

## 25. Phase 2C: Buy & sell, Today's catch, Lost & found, Jobs (2026-12-18, v1.8.0)

**Database:** migration `0012_classifieds.sql` is applied live. All four features share one table, `classifieds`.
- **Kinds:** sell, catch, lost, found, hiring and offering.
- **Fields:** title, details, category (sell only: fish, boats, bikes, phones or other), price and price_unit, quantity, village, place, phone and/or WhatsApp (at least one is required), up to 4 photos, and status (open, sold, resolved or closed).
- **Expiry and edits (set by the server):**
  - Catch posts expire at midnight island time, lost and found posts after 60 days, and everything else after 30 days.
  - Owners can't extend the expiry or change the owner or kind.
  - Only sell and catch posts can be marked sold, and only lost and found posts can be resolved.
- **Who can do what:**
  - Everyone can read posts, except between people who have blocked each other.
  - Only the owner can post or edit, and suspended accounts can't.
  - The owner or staff can delete.
  - Each person can post 20 times an hour.
- **Photos:** they go in the `market` bucket. Deleting a post or swapping its photos queues the old photos for deletion, and the daily orphan sweep now covers classifieds too, so their photos aren't removed by mistake.
- **Housekeeping (pg_cron `classifieds-housekeeping`, daily):** posts are deleted 30 days after they expire, along with their photos.
- **Moderation:** the report type `classified` is handled by the report queue and by remove.

**Rules test:** a rolled-back test as the 3 real accounts. All 13 checks passed, including that catch posts expire at 2026-12-19 00:00 IST.

**App** (`data/ClassifiedsRepository.kt`, `ui/classifieds/`): one list screen, one detail screen and one editor, which adapt to each type.
- **List:** search, filter chips (categories for sell; Lost/Found; Hiring/Services offered), paging of 30 at a time, and the owner's closed or ended posts listed below.
- **Detail:** a photo pager, price, quantity and place.
  - Other people get Call and WhatsApp buttons.
  - The owner gets Edit, Mark sold / Resolved / Close, Reopen and Delete.
  - Moderators get Remove, and everyone else gets Report.
- **Editor:** the fields change with the type, there are up to 4 photos, and photos left unsaved are deleted.
- **Where to find them:**
  - Market tab: tiles for Buy & sell, Today's catch and Jobs.
  - Island tab: a Lost & found tile.
  - Home ＋ Create: Sell something, Today's catch, Lost or found, Poll, and Job or service.

## 26. Phase 3: village themes, birthdays, Hijri and Nakaiy calendars (2026-12-18, v1.9.0)

**Village themes** (`ui/theme/VillageTheme.kt`)
- **Colours and emblems:** each village has a primary, secondary and tertiary colour, plus an emblem.

  | Village | Emblem | Colours |
  |---|---|---|
  | Kendiparty | 🔴 | red and white |
  | Falessery | drawn arrow | red and black |
  | Kudehi | 🐦 sparrow | sky blue and white |
  | Funhilol | 🐘 | yellow, grey and white |
  | Aloodi | 🐬 | orange and white |
  | Sedivalu | 🍍 | yellow and green |
  | Rammedu | 🗝️ | lime and black |
  | Boduathiri | 🐎 | lemon yellow and black |
  | New Boduathiri | 🐎 | yellow and red (changed at the user's request) |
  | Aoumagu | 💎 | blue and white |
  | Bada | ⭐ | pink and black |

- **The animation:** `VillageEmblem` bobs, sways and breathes. `VillageBackdrop` draws the primary-to-secondary gradient with a circling tertiary glow, ripple rings, the large emblem and small emblems drifting across. Both are still when reduce-motion is on.
- **The app accent:** the member's own village drives it, nudged until it meets WCAG AA contrast in each theme. It's on by default and can be switched off in Settings → Display → "{Village} colours", which falls back to the 6 app colours.
- **Where the village theme shows:**
  - Every tab header (`VillageHeader`, through `LocalVillageTheme`).
  - Profile covers when there's no cover photo (that person's village).
  - A band in the village's colours at the top of every post card.
  - A banner when the feed is filtered to a village.

**Birthdays** (migration `0013_birthdays.sql`)
- **Database:**
  - New `profiles` columns `birthdate` and `show_birthday` (default private). Other members can't read them, because of the column grants; only `my_profile()` returns them.
  - Trigger `guard_birthdate`: members must be 16 or older; future dates and dates before 1900 are refused.
  - `handle_new_user` takes the birth date from sign-up metadata, and leaves it empty if invalid.
  - `birthday_wishes`: one wish per person per year, only on the recipient's public birthday (island time; 29 Feb birthdays fall on 28 Feb), not to yourself and not between blocked people.
  - RPCs `birthdays_today()` and `my_birthday_wishes()`.
  - Rolled-back rules test: all 15 checks passed.
- **App:**
  - Sign-up asks for the date of birth (16+).
  - Profile setup and edit have the date of birth and a "Celebrate my birthday publicly" switch. `Profile.isComplete` now requires a birth date, so existing members add it after their next login.
  - Privacy has a birthday switch.
  - Home has a "🎂 Birthdays today" strip with Wish 🎈. On your own birthday the card opens a "Your birthday wishes" list.
  - Profiles show a birthday banner with a Wish button.
  - The year and age are never shown.

**Calendars** (`data/IslandCalendars.kt`, in Prayer times)
- **Hijri:**
  - Uses Android's ICU Umm al-Qura calendar, with a ±2-day adjustment in ⚙ for the local moon sighting.
  - The day strip shows the Hijri date, and a month grid sheet marks Ramadan, the Eids, Arafah, Ashura and other occasions.
- **Nakaiy:** the 27 seasons from the user's table, with dates and characteristics.
  - The day strip shows the current Nakaiy, and the full list starts at the current one.
  - 31 Oct isn't in the table, so it counts as Hey.

**Not tested on the phone yet.**

## 27. Push notifications (2026-12-19, v1.10.0)

- **Firebase project:** `minicoy-connect`, owned by the Firebase CLI account (Maliku Stories). The Android app is `com.minicoy.connect` and its client settings are in `app/google-services.json`.
- **How the app starts Firebase:** from code (`PushManager.init`), using settings read from `google-services.json` into BuildConfig. The Google Services build plugin isn't used, and FirebaseInitProvider is removed.
- **Server (migration `0014_push.sql`):**
  - `push_devices` holds one row per phone token, with its on/off choices: messages, orders, birthdays and ships (ships off by default).
  - `register_push_device` / `unregister_push_device` add and remove phones; each person can have up to 10.
  - Triggers on messages, orders (insert and status change), birthday_wishes and ship_updates (Minicoy only) call the Edge Function `push-send` through pg_net.
- **Edge Function `push-send`:**
  - Signs in to Google with the `FIREBASE_SERVICE_ACCOUNT` secret, which the user set in the dashboard. It's never in the app or the repository.
  - Sends high-priority data messages over FCM HTTP v1.
  - Skips muted chats and blocked people, and deletes tokens Firebase reports as no longer valid.
  - Kind `test` (ref = user id) is for delivery checks.
- **App:**
  - `MinicoyMessagingService` shows the notifications in four channels: Messages, Orders, Ship updates and Birthdays.
  - Tapping one opens the chat, order, Ships screen or Home.
  - The app asks for notification permission once after login, registers the phone on login and unregisters it before logout.
  - Settings → Notifications has a switch for each type.
- **Verified 2026-12-19:** a test sent from the server reached the user's phone (OnePlus, Android 16) and showed in the Messages channel.
- **Tooling:** the Firebase CLI runs through npx with its npm cache at `D:\AndroidDev\npm-cache`.

## 28. Continue with Google (2026-12-19, v1.11.0)

- **Why:** a sign-in option that needs no email delivery. Google has already verified the address, so Supabase's email-sending limits don't apply.
- **App flow:** the Credential Manager shows Google's account picker and returns a Google ID token. A random nonce is sent to Google as a SHA-256 hash and to Supabase raw. `supabase.auth.signInWith(IDToken) { provider = Google }` then creates the session.
  - The code is `AuthRepository.signInWithGoogle` and `AuthFlow.GoogleButton`.
- **Where the button appears:** first on the welcome screen, and above the forms on Log in and Sign up, followed by an "or use email" divider.
- **New Google users:** they go through the usual profile setup: village, @username, and date of birth (16+).
- **Google Cloud** (project minicoy-connect, Google Auth Platform):
  - Branding is set (name, support and contact email).
  - There's a Web client ("Supabase", with the redirect `https://vbupaojaacznzjttcurn.supabase.co/auth/v1/callback`) and an Android client (`com.minicoy.connect` with the release SHA-1).
  - The release and debug fingerprints are also registered in the Firebase Android app.
- **Supabase:** the Google provider is on, set up by the user with the Web client ID and secret. The secret is only in Supabase.
- **Client ID in the app:** `local.properties` → `google.web.client.id`, which becomes `BuildConfig.GOOGLE_WEB_CLIENT_ID`. It isn't a secret.
- **Publishing status: Testing.** Only test users listed in Google Auth Platform → Audience can sign in, up to 100. To let everyone in, publish the app; that needs a homepage and privacy policy link on the Branding page.
- **Verified 2026-12-19:** two real accounts signed in with Google on the user's phone and finished setup.
