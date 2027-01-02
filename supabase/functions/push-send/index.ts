// Minicoy Connect: sends push notifications through Firebase Cloud Messaging (HTTP v1).
// Called by database triggers (private.push_event) with {kind, ref}. Works out who should hear
// about it, honours each phone's on/off choices, muted chats and blocks, then sends data
// messages that the app turns into notifications. Tokens Firebase rejects are deleted.
// Secrets: FIREBASE_SERVICE_ACCOUNT (the service-account JSON, set in the Supabase dashboard).
// Auth: the same Vault-held token as the other internal functions. verify_jwt = false.
import { createClient } from "npm:@supabase/supabase-js@2";

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });

type Device = { token: string; user_id: string };
type Note = { title: string; body: string; channel: string; route: string; id: string; tag: string };

// ------------------------------------------------------------------ Google auth (cached ~55 min)
let cached: { token: string; until: number } | null = null;

function b64url(data: ArrayBuffer | string): string {
  const bytes = typeof data === "string" ? new TextEncoder().encode(data) : new Uint8Array(data);
  let s = "";
  for (const b of bytes) s += String.fromCharCode(b);
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

async function accessToken(sa: { client_email: string; private_key: string }): Promise<string> {
  if (cached && cached.until > Date.now()) return cached.token;
  const pem = sa.private_key.replace(/-----[^-]+-----/g, "").replace(/\s+/g, "");
  const der = Uint8Array.from(atob(pem), (c) => c.charCodeAt(0));
  const key = await crypto.subtle.importKey("pkcs8", der, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
  const now = Math.floor(Date.now() / 1000);
  const head = b64url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claims = b64url(JSON.stringify({
    iss: sa.client_email, scope: "https://www.googleapis.com/auth/firebase.messaging",
    aud: "https://oauth2.googleapis.com/token", iat: now, exp: now + 3600,
  }));
  const sig = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, new TextEncoder().encode(`${head}.${claims}`));
  const res = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion: `${head}.${claims}.${b64url(sig)}` }),
  });
  if (!res.ok) throw new Error(`Google auth failed: ${res.status} ${await res.text()}`);
  const t = await res.json();
  cached = { token: t.access_token, until: Date.now() + 55 * 60 * 1000 };
  return t.access_token;
}

// ------------------------------------------------------------------ helpers
const short = (s: string | null | undefined, n = 120) => {
  const t = (s ?? "").replace(/\s+/g, " ").trim();
  return t.length > n ? t.slice(0, n - 1) + "…" : t;
};
const rupees = (v: number) => (Number.isInteger(v) ? `₹${v}` : `₹${v.toFixed(2)}`);
const firstName = (s: string | null | undefined) => (s ?? "Someone").trim().split(/\s+/)[0] || "Someone";

Deno.serve(async (req) => {
  const db = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data: ok, error: authError } = await db.rpc("cleanup_token_ok", { token: req.headers.get("x-cleanup-token") ?? "" });
  if (authError) return json({ error: "auth check failed" }, 500);
  if (ok !== true) return json({ error: "forbidden" }, 403);

  const raw = Deno.env.get("FIREBASE_SERVICE_ACCOUNT");
  if (!raw) return json({ skipped: "FIREBASE_SERVICE_ACCOUNT is not set yet" }, 200);
  let sa: { client_email: string; private_key: string; project_id: string };
  try { sa = JSON.parse(raw); } catch { return json({ error: "FIREBASE_SERVICE_ACCOUNT is not valid JSON" }, 500); }

  const { kind, ref } = await req.json().catch(() => ({}));
  if (!kind || !ref) return json({ error: "kind and ref required" }, 400);

  // Who to tell (user ids, with the preference column that must be on), and what to say.
  let users: string[] = [];
  // "any" = every registered phone (announcements, business reviews), ignoring the per-topic switches.
  let pref: "messages" | "orders" | "birthdays" | "ships" | "any" = "messages";
  let note: Note | null = null;
  let everyone = false;

  if (kind === "message") {
    const { data: m } = await db.from("messages")
      .select("id, conversation_id, sender_id, body, kind, conversation:conversations(is_group, title), sender:profiles!messages_sender_id_fkey(full_name)")
      .eq("id", ref).maybeSingle();
    if (!m) return json({ skipped: "message gone" });
    const { data: members } = await db.from("conversation_members").select("user_id").eq("conversation_id", m.conversation_id);
    const ids = (members ?? []).map((x: { user_id: string }) => x.user_id).filter((u: string) => u !== m.sender_id);
    // Muted chats and blocks (either way) get nothing.
    const { data: muted } = await db.from("chat_settings").select("user_id")
      .eq("conversation_id", m.conversation_id).gt("muted_until", new Date().toISOString());
    const { data: blocks } = await db.from("blocks").select("blocker_id, blocked_id")
      .or(`blocker_id.eq.${m.sender_id},blocked_id.eq.${m.sender_id}`);
    const skip = new Set<string>([
      ...(muted ?? []).map((x: { user_id: string }) => x.user_id),
      ...(blocks ?? []).map((b: { blocker_id: string; blocked_id: string }) => (b.blocker_id === m.sender_id ? b.blocked_id : b.blocker_id)),
    ]);
    users = ids.filter((u: string) => !skip.has(u));
    const who = (m as any).sender?.full_name ?? "Someone";
    const conv = (m as any).conversation;
    const preview = ({ image: "Photo", video: "Video", file: "Document", voice: "Voice message" } as Record<string, string>)[m.kind] ?? "";
    const text = short([preview, m.body].filter(Boolean).join(": "));
    note = conv?.is_group
      ? { title: conv.title || "Group", body: `${firstName(who)}: ${text}`, channel: "messages", route: "chat", id: m.conversation_id, tag: `chat-${m.conversation_id}` }
      : { title: who, body: text || "New message", channel: "messages", route: "chat", id: m.conversation_id, tag: `chat-${m.conversation_id}` };
  } else if (kind === "order_new" || kind === "order_status") {
    const { data: o } = await db.from("orders")
      .select("id, status, code, total, item_count, customer_id, reject_reason, business:businesses!orders_business_id_fkey(name, owner_id), customer:profiles!orders_customer_id_fkey(full_name)")
      .eq("id", ref).maybeSingle();
    if (!o) return json({ skipped: "order gone" });
    const biz = (o as any).business;
    pref = "orders";
    if (kind === "order_new") {
      users = [biz.owner_id];
      note = { title: `New order · ${biz.name}`, body: `${firstName((o as any).customer?.full_name)} ordered ${o.item_count} item${o.item_count === 1 ? "" : "s"} · ${rupees(Number(o.total))} · code ${o.code}`,
        channel: "orders", route: "order", id: o.id, tag: `order-${o.id}` };
    } else if (o.status === "cancelled") {
      users = [biz.owner_id];
      note = { title: `Order cancelled · ${biz.name}`, body: `${firstName((o as any).customer?.full_name)} cancelled order ${o.code}.`, channel: "orders", route: "order", id: o.id, tag: `order-${o.id}` };
    } else {
      users = [o.customer_id];
      const body = ({
        accepted: `${biz.name} accepted your order and is preparing it.`,
        ready: `Your order is ready to collect. Show code ${o.code} and pay ${rupees(Number(o.total))} in cash.`,
        rejected: `${biz.name} couldn't take your order.${o.reject_reason ? " “" + short(o.reject_reason, 80) + "”" : ""}`,
      } as Record<string, string>)[o.status];
      if (!body) return json({ skipped: `no notice for ${o.status}` });
      note = { title: o.status === "ready" ? "Ready to collect" : `Order ${o.status}`, body, channel: "orders", route: "order", id: o.id, tag: `order-${o.id}` };
    }
  } else if (kind === "wish") {
    const { data: w } = await db.from("birthday_wishes").select("to_id, from:profiles!birthday_wishes_from_id_fkey(full_name)").eq("id", ref).maybeSingle();
    if (!w) return json({ skipped: "wish gone" });
    users = [w.to_id]; pref = "birthdays";
    note = { title: "Happy birthday!", body: `${(w as any).from?.full_name ?? "Someone"} wished you a happy birthday.`, channel: "birthdays", route: "home", id: "", tag: "birthday" };
  } else if (kind === "ship") {
    const { data: s } = await db.from("ship_updates").select("id, body, doc_title").eq("id", ref).maybeSingle();
    if (!s) return json({ skipped: "ship update gone" });
    everyone = true; pref = "ships";
    note = { title: "Ship update · Minicoy", body: short(s.doc_title || s.body.replace(/\*/g, ""), 140), channel: "ships", route: "ships", id: String(s.id), tag: `ship-${s.id}` };
  } else if (kind === "business_pending") {
    // Only the app owner reviews businesses (Admin app).
    const { data: b } = await db.from("businesses").select("id, name, kind, village").eq("id", ref).maybeSingle();
    if (!b) return json({ skipped: "business gone" });
    const { data: owner } = await db.rpc("app_owner_id");
    if (!owner) return json({ skipped: "no owner set" });
    users = [owner as string]; pref = "any";
    note = { title: "New business to review", body: short(`${b.name} · ${b.kind} · ${b.village}`), channel: "updates", route: "business", id: b.id, tag: `biz-${b.id}` };
  } else if (kind === "business_reviewed") {
    const { data: b } = await db.from("businesses").select("id, name, owner_id, status, review_note").eq("id", ref).maybeSingle();
    if (!b) return json({ skipped: "business gone" });
    users = [b.owner_id]; pref = "any";
    note = b.status === "approved"
      ? { title: "Your business is live", body: `${b.name} was approved and now shows in the Market.`, channel: "updates", route: "business", id: b.id, tag: `biz-${b.id}` }
      : { title: "Business needs changes", body: short(`${b.name} wasn't approved.${b.review_note ? " " + b.review_note : ""} Edit it to send it again.`), channel: "updates", route: "business", id: b.id, tag: `biz-${b.id}` };
  } else if (kind === "broadcast") {
    const { data: m } = await db.from("broadcasts").select("id, title, body").eq("id", ref).maybeSingle();
    if (!m) return json({ skipped: "broadcast gone" });
    everyone = true; pref = "any";
    // Tapping it opens the business it mentions ("@Its Name"), else the link in it, else Home.
    const { data: shop } = await db.rpc("first_business_mention", { body: m.body });
    const link = (m.body as string).match(/https:\/\/[^\s<>"]+/)?.[0].replace(/[.,;:!?)'*_]+$/, "");
    const to = shop ? { route: "business", id: shop as string } : link ? { route: "link", id: link } : { route: "home", id: "" };
    note = { title: m.title, body: m.body, channel: "updates", ...to, tag: `broadcast-${m.id}` };
  } else if (kind === "test") {
    // A check that delivery works: only ever to the one account named in ref.
    users = [ref]; pref = "messages";
    note = { title: "Minicoy Connect", body: "Notifications are working on this phone.", channel: "messages", route: "home", id: "", tag: "test" };
  } else {
    return json({ error: `unknown kind ${kind}` }, 400);
  }
  if (!note) return json({ skipped: "nothing to say" });

  let q = db.from("push_devices").select("token, user_id");
  if (pref !== "any") q = q.eq(pref, true);
  if (!everyone) {
    if (users.length === 0) return json({ sent: 0 });
    q = q.in("user_id", users);
  }
  const { data: devices, error: devErr } = await q.limit(5000);
  if (devErr) return json({ error: devErr.message }, 500);
  if (!devices || devices.length === 0) return json({ sent: 0 });

  const access = await accessToken(sa);
  const url = `https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`;
  let sent = 0;
  const dead: string[] = [];
  let firstError: string | null = null;
  // Send in small parallel batches.
  for (let i = 0; i < devices.length; i += 50) {
    await Promise.all((devices as Device[]).slice(i, i + 50).map(async (d) => {
      const res = await fetch(url, {
        method: "POST",
        headers: { Authorization: `Bearer ${access}`, "Content-Type": "application/json" },
        body: JSON.stringify({
          message: {
            token: d.token,
            data: { title: note!.title, body: note!.body, channel: note!.channel, route: note!.route, id: note!.id, tag: note!.tag },
            android: { priority: "HIGH", ttl: kind === "ship" ? "21600s" : "86400s" },
          },
        }),
      });
      if (res.ok) { sent++; return; }
      const err = await res.text();
      firstError ??= `${res.status} ${err.slice(0, 300)}`;
      if (res.status === 404 || err.includes("UNREGISTERED") || err.includes("registration-token-not-registered")) dead.push(d.token);
    }));
  }
  if (dead.length) await db.from("push_devices").delete().in("token", dead);
  return json({ kind, sent, removed: dead.length, firstError });
});
