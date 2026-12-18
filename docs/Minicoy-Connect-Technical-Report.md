# Minicoy Connect: Technical Report

**App version:** 1.1.0 (version code 2) · **Report date:** 17 December 2026 · **Supabase project:** `minicoy-connect` (`vbupaojaacznzjttcurn`, Mumbai)

**Scope:** all 76 Kotlin source files (10,857 lines), the 5 SQL migration files and the build setup were read, and the live Supabase project was checked with read-only queries.

**Status labels used below:**

- **Done:** code is complete and compiles.
- **Partial:** works, but something is missing.
- **Bug:** a confirmed defect in the code.
- **Missing:** not in the code at all.

**Important:** nothing has been run on a phone or emulator, so "Done" means "written and compiles", not "tested". The database rules were tested earlier with rolled-back SQL checks.

## 1. Project overview

| Item | Value |
|---|---|
| App | Native Android, Kotlin, Jetpack Compose with Material 3 |
| Package | `com.minicoy.connect`, version 1.1.0 (code 2) |
| Android versions | Runs on Android 8.0 (API 26) and up; built against API 37.2 |
| Main tools | Gradle 9.9.4, AGP 9.5.3, Kotlin 2.5.0, Compose BOM 2026.12.00 |
| Backend | Supabase (Postgres, Auth, Storage, Realtime) through the `supabase-kt` 3.9.0 library |
| Other libraries | Coil 3 (images), Ktor OkHttp (network), kotlinx.serialization (JSON), navigation-compose 2.10.2 (type-safe routes) |
| Builds | `build.ps1` keeps all tooling on `D:\AndroidDev`. Release builds are shrunk with R8 and signed with the key in `D:\AndroidDev\keys` |
| Release APKs | `release\MinicoyConnect-1.0.0.apk` and `release\MinicoyConnect-1.1.0.apk` |
| Missing | No git repository, no tests (there is only `app/src/main`), no CI |

**Configuration:**

- `local.properties` holds `supabase.url`, `supabase.key` and `release.signing`; these are compiled into `BuildConfig`.
- If the Supabase values are missing, the app only shows a "Server not configured" screen.
- The key is Supabase's publishable key, which is safe to ship inside an app.

## 2. App structure

- **Single activity.** `MainActivity.kt` does four things:
  - shows the system splash screen;
  - draws edge to edge, with the status-bar style following the app's theme;
  - handles the `minicoy://login-callback` links from confirmation and reset emails;
  - shows the main app with the animated intro on top.
- **Manual dependency setup.** `data/AppContainer.kt` creates one Supabase client (Auth with PKCE sign-in, Postgrest, Storage, Realtime) and these shared objects:
  - Repositories: `AuthRepository`, `ProfileRepository`, `FeedRepository`, `AnnouncementRepository`, `DirectoryRepository`, `ChatRepository`, `ModerationRepository`, `WeatherRepository`
  - Stores: `OfflineCache`, `AppearanceStore`
- **Screen logic (MVVM).** Each screen has a ViewModel that exposes its state as a `StateFlow`. ViewModels are created with `viewModel { … }` using objects from the container.
- **Keeping screens in step.** Repositories announce changes on shared flows (`FeedChange`, `NewsChange`, `DirectoryChange`, `ChatEvent`). For example, deleting a post on its detail screen also removes it from the feed list.
- **App states.** `AppViewModel` follows the Supabase login status and moves between these states:
  - `Loading`, `SignedOut`, `SetNewPassword`, `LoadFailed`, `NeedsProfile` (no name or village yet), `Ready`
- **Error messages.** `data/UserMessages.kt` turns network, auth and database errors into friendly sentences. A database permission refusal (code `42501`) becomes "If your account was suspended, contact a moderator…".

## 3. Navigation and screens

**Root:** `MinicoyAppRoot` fades between the auth flow, profile setup, the error screen and `MainTabs`.

**Tabs** (shown in the custom `SpotlightNavBar`): Feed, News, Directory, Chats (with an unread badge) and Profile. The bar hides on detail screens.

**Routes (17, type-safe):**

| Area | Routes |
|---|---|
| Tabs | `FeedRoute`, `NewsRoute`, `DirectoryRoute`, `ChatsRoute`, `ProfileRoute` |
| Feed | `ComposePostRoute`, `PostDetailRoute(postId)`, `WeatherRoute` |
| News | `NoticeRoute(id)`, `EditNoticeRoute(id?)` |
| Directory | `ListingRoute(id)`, `EditListingRoute(id?)` |
| Chat | `ChatRoute(id)`, `NewChatRoute(mode, addTo?)` |
| Profile | `EditProfileRoute`, `BlockedRoute`, `ModerationRoute` |

**Transitions:**

- Between tabs: fade plus a slight scale.
- Into detail screens: slide.
- Weather card: zooms in and out.

**Chat list lifetime:** the chat-list ViewModel belongs to a custom owner that lives only while the user is signed in. This keeps the unread badge live on every tab, and it is cleared on logout. It also refreshes whenever the app comes back to the foreground.

## 4. Modules

### 4.1 Authentication: Done (needs dashboard setup)

**What it does:**

- Sign-up with email and password. The user's name goes into the account metadata, and a database trigger (`handle_new_user`) creates their profile row.
- Email confirmation is required. If someone tries to log in unconfirmed, the error becomes `EmailNotConfirmedException`, and there's a "resend" button with a cooldown.
- Login, logout, and forgot-password, which sends a reset link to `minicoy://login-callback/reset`. Opening that link shows the `SetNewPassword` screen.
- The login is remembered between launches (supabase-kt saves the session).

**Checks on the phone:** a valid email format, and a password of at least 8 characters.

**Two settings that are on the Supabase dashboard, not in the code:**

- **Redirect URL:** `minicoy://**` must be on the redirect list. Not confirmed as added. Until it is, confirmation links open a broken page instead of the app, and reset links fail.
- **Leaked-password protection:** off. The Supabase security check reports it.

### 4.2 Profiles: Done (one storage leak)

- **Fields:** `full_name` (up to 80 characters), `village` (picked from 11 villages plus "Outside Minicoy", see `data/Villages.kt`), `bio` (up to 300), `avatar_url`, `role`, `suspended`.
- **Photos:** resized on the phone to 512px JPEG, with the camera's rotation corrected. They're uploaded to `avatars/<user id>/avatar-<time>.jpg`.
- **Setup:** the profile counts as complete once it has a name and a village. Until then the app shows the setup screen.
- **Bug:** each new photo is uploaded under a new name and the old file is never deleted, so storage fills with unused files.
- **Bug (out-of-date profile):** `AppViewModel` loads the profile only when the app isn't already `Ready`. So a role change or suspension made on the server doesn't show in a running app until it's restarted. The server still enforces both straight away; only the app's display (badges, buttons) lags.

### 4.3 Community feed: Done (with bugs)

**Reading the feed:**

- Comes from the `posts_feed` view, which runs with the caller's own permissions. It adds the author's name, photo and village, like and comment counts, and `liked_by_me`, and leaves out posts by people you've blocked.
- 20 posts per page, newest first, loading the next page with `created_at < last`.
- Village filter, pull-to-refresh, and an offline copy of the first page (unfiltered feed only).

**Writing:**

- Posts: 1–4,000 characters, with an optional photo resized to 1080px and stored in `post-images/<uid>/`.
- Likes: instant on screen, saved with an upsert that ignores duplicates, and undone if the save fails.
- Comments: 1–1,000 characters, up to 500 loaded, oldest first.
- Delete a post or comment (the author, or staff), report, and block the author.

**Bugs and gaps:**

- **Bug:** when staff delete someone else's post (or remove one through a report), the photo stays in storage. Only the owner may delete their files, and the app hides that error on purpose (`runCatching`).
- **Bug (minor):** paging by `created_at < last` skips posts that share exactly the same timestamp.
- **Missing:** editing posts or comments. The database rules allow editing your own post; the app has no screen for it.

### 4.4 News, announcements and events: Done

**Notices:**

- Categories: `news`, `event`, `transport`, `utility`. Title up to 120 characters, body up to 4,000, optional `event_at` date, and a `pinned` flag.
- **Anyone can post** (changed by `0003_open_news`). Authors edit and delete their own notices; staff can edit, delete and pin any.
- A trigger (`guard_announcement_pin`) means only staff can pin, and nobody can change a notice's author.

**What the screens show:**

- Pinned notices, then up to 10 upcoming events (including those that started in the last 6 hours), then the latest notices, 20 per page.
- Category filters and an offline copy.
- On a notice: add to calendar (no permission needed), share as text, and report.

### 4.5 People and services directory: Done

- **Listings:** name, one of 9 categories, village, phone, WhatsApp number, description (up to 500 characters) and a `verified` flag. A trigger (`guard_directory_verified`) means only staff can set `verified`.
- **Loading and search:** the whole directory loads at once (up to 1,000 listings) and is searched on the phone, so search works on a weak signal. Recent searches are saved on the phone only.
- **Contact buttons:** Call (`tel:`), WhatsApp (`wa.me`, adding +91 to 10-digit numbers), Share, and "Message", which opens a chat with the owner.
- **Permissions:** owners edit and delete their own listings; staff can verify or delete any.

### 4.6 Chat: Partial

**Done:**

- **Direct chats:** `start_direct_chat` opens an existing one-to-one chat or creates one. It refuses if either person has blocked the other.
- **Groups:** `create_group_chat` (up to 255 members, skipping anyone blocked either way). Only the creator can add people later (`add_group_members`). Anyone can leave.
- **Chat list:** `my_conversations()` returns everything in one query: the other person's name and photo, the last message, the unread count and the member count. An empty chat someone else started stays hidden until they write.
- **Live updates:** new messages arrive through Supabase Realtime on `messages` inserts. Realtime applies the same access rules, so users only receive messages from their own chats. One shared connection feeds the chat list and badge; each open chat has its own.
- **Sending:** the message appears at once as "sending", then is replaced by the saved copy. The server sets the time (`message_server_time`), and the "last activity" time updates by trigger. Read state uses the server clock (`mark_conversation_read`).
- **Older messages:** 50 per page. Users can delete their own messages, report a message or person, and block or unblock.

**Gaps:**

- **Partial:** deleting a message isn't sent live, so others keep seeing it until they reopen the chat (only inserts are subscribed to).
- **Partial:** messages are text only. No photos, voice notes or typing indicators.
- **Bug (database logic):** `add_group_members` checks that the caller *created* the group, not that they're still *in* it. A creator who left can still add people, including themselves.
- **Gap:** a suspended user can't send messages, but can still start an empty direct chat (the chat-starting function doesn't check suspension).

### 4.7 Safety and moderation: Partial

**Blocking:**

- Hides the blocked person's posts (through the view), comments, notices and listings, and their messages in groups, including live ones.
- Stops new messages in a one-to-one chat; the old history stays.
- The Blocked People screen lets the user unblock.

**Reporting:** works on posts, comments, notices, listings, messages and profiles. Reasons are 1–500 characters. The reporter can see their own reports; staff see all of them.

**Moderation screen** (staff only):

- **Reports tab:** uses `staff_report_queue`, which runs with elevated rights so staff can see reported chat messages from chats they aren't in. For each report it shows a preview, the author, whether the author is suspended, and how many open reports the item has. Actions:
  - **Remove** deletes the content and closes every open report on it.
  - **Dismiss** closes this report.
  - **Mark reviewed**, used for profiles.
  - **Open** works only for posts, notices and listings.
- **Suspension:** `set_suspended` is for staff only and can't be used on yourself or other staff. A suspended account can still read, report and block, but can't post, comment, share news, list services or send messages (enforced in the database rules).
- **Team tab** (admins only): `set_user_role` makes someone a member, moderator or admin, and clears any suspension. An admin can't remove their own admin role.
- **Role safety:** a trigger (`guard_profile_role`) stops anyone except admins changing a role, but allows changes from the SQL editor.

**Gaps:**

- **Partial:** reported comments and chat messages can't be opened in context; staff see only the preview.
- **Gap:** suspension blocks creating things but not editing them. A suspended user can still edit their own notices, listings and profile text through the API.
- **Missing:** rate limits or spam protection, a moderation log (who removed what), and appeals.

### 4.8 Live weather: Done

- **Data:** `data/WeatherRepository.kt` uses Open-Meteo's forecast and marine services (free, no key, CC BY 4.0) for Minicoy at 8.2833, 73.05.
  - The marine data is optional: if it fails, the card still shows.
  - A reading counts as fresh for 10 minutes and is saved for offline use.
- **Display:** `ui/weather/SkyScene.kt` maps Open-Meteo weather codes to 8 sky types and draws an animated scene: sun, moon, stars, clouds, rain with splashes, and lightning.
  - **Compact card:** at the top of the Feed.
  - **Full card:** hourly forecast plus an Air / Sea / Sun switch. It credits Open-Meteo.

### 4.9 Design, motion and theme: Done

- **Motion kit** (`ui/motion`):
  - shared easing curves;
  - rise-in and card-in animations;
  - list items that animate in once;
  - press squash on cards;
  - letter-by-letter titles;
  - shimmer placeholders while loading;
  - ocean headers with waves (`WaveHeader`);
  - the spotlight tab bar;
  - line icons built from the design file's SVG paths.
- The moving backgrounds stop when the phone's "Remove animations" setting is on.
- **Animated splash** (`SplashIntro`): plays on a fresh launch, then waits until the login state is known.
- **Theme:** a light theme and a "night lagoon" dark theme. Profile → Appearance offers Same as phone, Light or Dark, saved on the phone.
- **Icons:** the adaptive launcher icon and the one-colour themed icon are made from the owner's logo.

### 4.10 Offline support: Partial

- **What it does:** `data/OfflineCache.kt` saves JSON copies of the feed's first page, news, the directory, the chat list and the weather. Writes go through a temporary file so a crash can't leave a half-written copy. The copies are deleted on logout.
- **What's missing:** there's no offline queue, so posts and messages written offline fail with an error (an unsent message goes back into the text box). Opened chats and post details aren't saved.

## 5. Database (live)

**Migrations:** 7 are applied on the server. They match the 5 local files, because `chat_mark_read` and `message_server_time` were applied separately but are included in `0004_chat_helpers.sql`.

**Tables** (all with row-level security on):

| Table | Purpose | Key relationships |
|---|---|---|
| `profiles` | One row per account | `id` → `auth.users` (deleted with the account) |
| `posts` | Feed posts | `author_id` → profiles |
| `post_likes` | Likes; one per person per post (key: `post_id`, `user_id`) | → posts, profiles |
| `comments` | Comments on posts | → posts, profiles |
| `announcements` | News and notices | `author_id` → profiles |
| `directory_entries` | Listings | `owner_id` → profiles |
| `conversations` | Chats | `created_by` → profiles |
| `conversation_members` | Who is in each chat, and when they last read it | → conversations, profiles |
| `messages` | Chat messages | → conversations, profiles |
| `blocks` | Who blocked whom (one row per pair; you can't block yourself) | → profiles, both columns |
| `reports` | Reports, with status open, reviewed or dismissed | `target_id` points at the item but has no database link (it can be any of 6 types) |

Deleting a user removes everything they created. Deleting a post removes its likes and comments, and deleting a chat removes its members and messages.

**Other database objects:**

- **View:** `posts_feed`, which runs with the caller's own permissions.
- **Policies:** 36 access rules (public tables plus the image-folder rules).
- **Helper functions** (in the `private` schema, with elevated rights):
  - Who is calling: `is_staff`, `is_admin`, `is_member`, `is_group`, `i_blocked`, `is_active`
  - Triggers: `handle_new_user`, `guard_profile_role`, `guard_profile_suspended`, `guard_announcement_pin`, `guard_directory_verified`, `guard_direct_block`, `touch_conversation`, `message_server_time`
- **API functions** the app calls:
  - Chat: `start_direct_chat`, `create_group_chat`, `add_group_members`, `my_conversations`, `mark_conversation_read`
  - Moderation: `set_suspended`, `set_user_role`, `staff_report_queue`, `resolve_report`
- All of these refuse calls from users who aren't logged in. The 7 that run with elevated rights each check permissions inside; the Supabase security check lists these 7 as warnings, which is expected.
- **Storage:**
  - `avatars`: public, 3 MB limit.
  - `post-images`: public, 5 MB limit.
  - Both accept only JPEG, PNG or WebP. Users can upload, update and delete only inside their own `<uid>/` folder.
- **Realtime:** only `public.messages` is published.
- **Edge functions:** none.
- **Current data (17 Dec 2026):**
  - 2 accounts, both admins
  - 1 post, 2 likes, 1 notice, 1 listing
  - 1 chat with 3 messages
  - 3 stored files, 0 reports
- **Performance:** 9 indexes haven't been used yet. That's normal with so little data; no action needed.

**Two security points to know:**

1. **Public image buckets:** anyone who has a photo's link can open it without logging in, even though the rest of the app needs a login.
2. **Blocking is filtered, not hidden:** the `posts` table itself is readable by all logged-in users. Blocked authors are only filtered out by `posts_feed`, so blocking hides content in the app but isn't a privacy wall.

## 6. Summary of issues

**Bugs:**

1. Photos stay in storage when staff delete someone's post or remove it through a report (§4.3).
2. Old profile photos are never deleted (§4.2).
3. Role and suspension changes don't show in a running app until it's restarted (§4.2).
4. Deleted chat messages stay visible to others until they reload the chat (§4.6).
5. A group creator who left can still add members, including themselves (§4.6).
6. Feed and news paging can skip items that share the exact same timestamp (§4.3).

**Gaps in suspension:** suspended users can still edit their own notices, listings and profile, and can start empty chats.

**Partial features:**

- Moderators can't open reported comments or messages in context.
- Text-only chat.
- Offline copies are read-only.

**Missing:**

- **Push notifications:** these need Firebase. Until then, messages and news arrive only while the app is open.
- **Account deletion inside the app:** Google Play requires this.
- **Other missing features:**
  - Editing posts and comments
  - Chat photos
  - Rate limiting and spam protection
  - A moderation log
  - Search in the feed
  - Languages other than English
  - Tests, git and CI

**Setup outside the code:**

- Add the redirect URL `minicoy://**` in Supabase.
- Set up a proper email service (the built-in sender is heavily rate-limited).
- Turn on leaked-password protection.
- Back up `D:\AndroidDev\keys`.

**Not verified:** nothing has run on a real device or emulator. Animations, layouts on different screen sizes, sending and receiving live messages, and the email-link handling have all only been compiled, not seen working.
