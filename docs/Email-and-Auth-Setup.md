# Minicoy Connect: email and sign-in setup (Supabase dashboard)

These steps can only be done by the project owner in the Supabase dashboard
(project `minicoy-connect`). Nothing here goes into the Android app: SMTP passwords
and the service-role key stay on Supabase's servers.

Dashboard: https://supabase.com/dashboard/project/vbupaojaacznzjttcurn

---

## 1. What the app (v1.3.0) does

- **Sign-up:** name, @username, email and password. The username is checked on the
  server as you type and again when the account is created.
- **Email confirmation:** the email contains a **6-digit code** (typed into the app)
  and the usual **link**. Either works. Verification is always done by Supabase;
  the app never marks an email confirmed by itself.
- **Resend code:** available after a 60-second cooldown. Supabase also rate-limits
  sends on its side.
- **Duplicate email:** if the email already has a confirmed account, the app says so
  and suggests logging in or resetting the password.
- **Password reset:** a code (or link) is emailed. The code is entered in the app,
  then a new password is chosen.
- **Signed in:** change password (needs the current one), log out, log out of all
  devices, delete account.

The code entry only works once the email templates include the code (step 3).
Until then, people can still confirm with the link.

---

## 2. Use your own email sender (SMTP)

> **Current setup (2026-12-21):** Gmail SMTP through the Maliku Stories Gmail, with an
> app password (no domain needed, free). Host `smtp.gmail.com`, port 465, username and
> sender = that Gmail address, sender name `Minicoy Connect`. Emails per hour: 30.
> Gmail allows roughly 500 emails a day for a personal account. If that Gmail's
> password changes, the app password stops working: create a new one at
> myaccount.google.com/apppasswords and paste it into the SMTP settings.
> With a domain later, switch to Resend (host `smtp.resend.com`, port 465, username
> `resend`, password = Resend API key). Nothing in the app changes.

Supabase's built-in sender is for testing only. It sends only to a few addresses
per hour and may not deliver reliably. Before real people sign up, connect an email
provider.

**Authentication → Emails → SMTP Settings → Enable custom SMTP**

| Field | What to enter |
|---|---|
| Sender email | e.g. `no-reply@yourdomain` (must be verified at the provider) |
| Sender name | `Minicoy Connect` |
| Host / Port | from the provider (usually port 587) |
| Username / Password | the SMTP key from the provider, **not** your account password |

### Free options (check the current limits on each provider's pricing page)

These figures were correct when written. Free plans change, so check before you rely on them.
None of these is unlimited, and none is guaranteed free forever.

- **Brevo:** a free plan of about **300 emails per day**. You need to verify a
  sender address, and adding a domain is recommended so mail doesn't land in spam.
- **Resend:** a free plan of about **3,000 emails per month, 100 per day**. It
  needs a domain you own, verified with DNS records.
- **Gmail SMTP (app password):** this works for small tests. Google limits daily
  sending, and mail from a personal Gmail address is more likely to be marked
  as spam. It isn't recommended for launch.

With your own domain (for example from a registrar for about ₹800–1,000 a year), add the
**SPF, DKIM and DMARC** records your provider gives you. This is the biggest factor in
emails reaching the inbox instead of spam.

### Rate limits

After enabling SMTP, see **Authentication → Rate Limits**. These limits control
how many emails Supabase sends per hour across all users. Keep them modest, for
example 30 per hour at first, to limit abuse, and raise them if real sign-ups are
blocked.

---

## 3. Add the code to the email templates

**Authentication → Emails → Templates**

**Confirm signup.** Keep the link and add the code:

```html
<h2>Welcome to Minicoy Connect</h2>
<p>Your confirmation code is:</p>
<p style="font-size:28px;letter-spacing:6px;font-weight:bold">{{ .Token }}</p>
<p>Enter it in the app, or tap this link on your phone:</p>
<p><a href="{{ .ConfirmationURL }}">Confirm my email</a></p>
<p>If you didn't sign up, ignore this email.</p>
```

**Reset password**

```html
<h2>Reset your Minicoy Connect password</h2>
<p>Your code is:</p>
<p style="font-size:28px;letter-spacing:6px;font-weight:bold">{{ .Token }}</p>
<p>Enter it in the app to choose a new password, or <a href="{{ .ConfirmationURL }}">tap here</a>.</p>
<p>If you didn't ask for this, you can ignore this email. Your password won't change.</p>
```

The app accepts codes of 6 to 10 digits, so it works whatever **Email OTP length**
is set to.

---

## 4. Other settings

| Where | Setting | Recommended |
|---|---|---|
| Authentication → Providers → Email | Confirm email | **On** (already on) |
| Authentication → Providers → Email | Email OTP expiration | 3600 s (1 hour) or less |
| Authentication → Providers → Email | Secure email change | On |
| Authentication → URL Configuration → Redirect URLs | add `minicoy://**` | **Required** for the links to open the app |
| Authentication → Attack Protection | Leaked password protection | On, if your plan allows it |
| Authentication → Attack Protection | CAPTCHA | Optional later if bots appear. It needs app changes. |
| Authentication → Sessions | Inactivity / time-box | Optional |

---

## 5. What is protected on the server (already live)

- **Emails** are only in Supabase Auth. Other users can't read them through any
  table, view or function.
- **Roles, suspension and privacy settings** can't be read for other people.
  Each person reads their own through `my_profile()`. Staff use
  `staff_people()`, which shows roles but not emails.
- **Usernames** must be unique and 3–20 characters long, using lowercase letters,
  numbers, `.` and `_`. Names such as admin, moderator, official and minicoy are reserved.
  - **Changing it:** choosing your first username doesn't count as a change, so you
    can fix it once. After a change, the next one waits 30 days.
  - **Old names:** a username someone gave up is held for 14 days before anyone
    else can take it.
- **Private accounts** are enforced by database rules (RLS). Their posts, comments,
  likes and follower lists are hidden from anyone who isn't an approved follower.
  Island staff can still see them for moderation.
- **Blocks** end any follows between the two people, both ways. They also hide each
  person's profile, posts and search results from the other.
- **Rate limits per user per hour** (staff are exempt):
  - 15 posts
  - 60 comments
  - 20 reports
  - 300 messages
  - 10 directory listings
  - 100 new follows
- **Deleting an account** removes the person's profile, posts, comments, likes,
  follows, saves, listings and messages. Their photos are queued for removal from
  storage. Groups they started stay, for the remaining members.

---

## 6. Honest limits

- There are no push notifications yet. Activity and messages show when the app is
  opened. Push needs a Firebase project, which is a separate step.
- Profiles are shared as text naming the @username. There's no public web page
  for a profile, because the project has no website or domain.
- The built-in Supabase email sender won't work for a real launch. Step 2 is
  required before inviting more than a handful of people.
