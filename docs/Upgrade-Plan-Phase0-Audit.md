# Minicoy Connect: Phase 0 audit and upgrade plan

*18 Dec 2026 · version 1.4.0 · checked on your phone (CPH2613, Android 16, 1080×2412) plus the code*

No code was changed for this audit.

---

## 1. Health check (measured on your phone)

| Check | Result |
|---|---|
| Crashes / app errors in the log | **None** during the whole session (Home, News, Directory, Chats, a chat, Profile, menu, Settings, Moderation) |
| Smoothness | 11,445 frames drawn, 4.4% janky; 95% of frames drawn in 14 ms or less. This is good. |
| Memory | 117 MB, normal for an image-heavy Compose app |
| Server errors | None from the app. Logs only show a few expired-token calls right after opening the app, and those recover by themselves. |

**Not checked on the phone:** sign-up, login and password reset, because these would need logging you out. I checked them from the code and your screenshots instead.

---

## 2. Issues found, by priority

### P0: broken or blocking

1. **Home has no visible way to post when the feed is empty.**
   - The "New post" button is hidden when there are no posts, and the "Share something" prompt is now pushed below the news and suggestions strips.
   - Result: a new user sees no way to post without scrolling.
2. **Account suggestions:** remove them, as you asked.
3. **The tab bar ignores the app colour.** The lamp and light under the selected tab stay teal even when the app colour is Ocean, Palm and so on.
4. **Text cut off:**
   - The News and Directory header subtitles ("…ship tim…", "…on Mali…").
   - The weather card's Wind value ("9 km…").
5. **Email codes are not active yet.** This needs your Supabase template change, explained in `docs/Email-and-Auth-Setup.md`.

### P1: inconsistent design or confusing flow

6. **Three different empty-state styles.** Moderation uses an emoji (🌴) with a left-aligned description, Home uses an animated icon circle, and Profile uses plain text. These should become one component.
7. **Settings:** the "App colour" icon has no tinted square, unlike every other row there.
8. **Chats header:** the chat icon, the add-group icon and the "New chat" button overlap. Replace them with one "New chat" button whose sheet offers "New group".
9. **Profile with no posts** has no "Create post" button.
10. **News categories** are still a sideways-scrolling strip, the same problem you raised about villages. With only 5 categories, they can wrap onto two rows.
11. **Back gesture:** Android 16's predictive back (the preview animation when swiping back) isn't switched on.
12. **Malayalam and Mahl (Thaana):**
    - The app font (Plus Jakarta) has no Malayalam or Thaana letters, so Android substitutes its own system fonts.
    - Malayalam should work. Thaana is written right-to-left, so posts, comments and chat bubbles need to align it to the right, which they don't do yet.
    - Neither has been tested with real text.
13. **Cards and headers:** sizes and corner rounding differ slightly between tabs. One shared header and card set will fix this.
14. **Initials avatars** (AB, D): add a gentle "Add a photo" prompt for people without a photo.

### P2: performance (already good, keep it that way)

15. **Paging:**
    - Already in place for the feed, news and chats.
    - The directory loads every listing at once. That's fine for now, but it needs paging beyond about 500 listings.
    - Every new feature list gets paging from the start.
16. **Images:**
    - Already shrunk before upload: posts to 1080px, avatars to 512px, covers to 1280px, and the image library caches them.
    - New photos (businesses, menus, items for sale) will be shrunk the same way.
17. **Offline:** saved copies currently cover the feed, news, directory and chats. New lists such as ships, prayer times and offers get saved copies too.

---

## 3. Proposed navigation (existing + all new features)

Five tabs; everything new has one clear home:

| Tab | Contains |
|---|---|
| **Home** | Posts feed; a "Today" strip (next ship, next prayer, today's catch, live offers, latest notice); **＋ Create** button in the header |
| **Island** | News (official and community), **Ships**, **Prayer times**, **Polls**, **Lost & found**, **Blood donors** |
| **Market** | **Businesses** (restaurants, shops, markets), **Offers**, **Buy & sell**, **Today's catch**, **Jobs & services**, plus the current Directory |
| **Chats** | Unchanged |
| **Profile** | Your profile. ☰ menu: Settings, Saved, Activity, **My orders**, **My business** (orders inbox), **My listings**, **Blood donor status**, Find people, Moderation (staff), Help |

**＋ Create** opens one sheet with: Post · Sell an item · Today's catch · Lost/found · Poll · Job · Notice (staff). It's one tap from anywhere on Home, which keeps posting quick.

**How the new features share one engine:** Buy & sell, Today's catch, Lost & found and Jobs are all listings with a photo, price, village and contact. I'll build one shared listings engine with a type for each. That means one set of database rules, one moderation path and one paging system, which makes them faster to build and harder to break.

---

## 4. Phase plan (I wait for your OK before each phase)

### Phase 1: fixes, design system and flows (about 1 release)

- **Fixes:** every approved issue from section 2.
- **Design system:**
  - Colours: the 6 app colours, also applied to the tab bar.
  - Type scale: 4 sizes and 2 weights.
  - Spacing: the 8-point grid.
  - One card style, one header, one empty / loading / error component, and one button set.
- **Navigation:** the new 5-tab layout and the ＋ Create sheet. New features start as "coming soon" placeholders that are hidden until Phase 2.
- **Malayalam and Thaana:** bundle Noto Sans Malayalam and Noto Sans Thaana (about 0.5 MB total), and align Thaana text right-to-left automatically.
- **Back gesture:** turn on predictive back.

### Phase 2: new features (suggested as 3 releases)

- **2A: Businesses, Offers, Food orders.**
  - Business pages with hours, photos and a verified badge.
  - Restaurant menus and shop products.
  - Offers that expire on their own.
  - Cash-only orders with pickup or delivery. The owner can accept, reject or mark the order ready, and the customer sees its status.
- **2B: Ships, Prayer times, Polls, Blood donors.**
  - A LakShip Telegram reader, as a server task every 10 minutes, labelled "Source: LakShip (unofficial). Confirm times at the port."
  - Daily prayer times with optional reminders.
  - Polls with 2–4 options and one vote per person.
  - An opt-in donor list that donors can leave at any time.
- **2C: Buy & sell, Today's catch, Lost & found, Jobs.** All four run on the shared listings engine.

Every feature gets:
- database tables protected by database rules (RLS)
- reports that go into the existing Moderation queue
- photo clean-up when posts are deleted
- spam limits
- paging and offline copies

### Phase 3: test and release

- An updated test checklist covering every screen.
- A test run on your phone over USB, like today's.
- A signed APK with a new version number and changelog.

---

## 5. Decisions I need from you

1. **Push notifications** (ship alerts, orders, messages):
   - These need a free Firebase project, so you'd create one and send me its `google-services.json` file.
   - Without it, alerts only appear when the app is open.
   - **Prayer reminders don't need Firebase**, because they can be scheduled on the phone itself.
2. **Prayer times:** which timetable should the app follow?
   - The times your local mosque uses.
   - Or a standard calculation method, for example the Karachi method with Shafi'i Asr, which is common in Lakshadweep.
3. **Food delivery:** does the restaurant deliver itself, and should it be able to set a delivery fee and a minimum order?
4. **LakShip:**
   - Reading the public Telegram preview page works today, but Telegram can change or block it at any time. It will be labelled unofficial, as you asked.
   - The "latest pinned schedule PDF" can only be picked up if the PDF appears as a post on that page. Telegram's preview page doesn't mark which post is pinned.
5. **Storage:**
   - Supabase's free plan holds 1 GB of files.
   - Business, menu and sale photos will fill it faster than posts did. Shrinking images keeps each photo at about 150–250 KB, roughly 4,000–6,000 photos in total.
   - After that, the next Supabase plan starts at $25 a month.
