// Minicoy Connect: reads the public preview of the LakShip Telegram channel (t.me/s/lakport),
// keeps posts that mention Minicoy (MCY / Minicoy / Maliku) plus ship schedule PDFs, and stores
// them in public.ship_updates. Called every 10 minutes by pg_cron. Unofficial: the app labels it
// "Source: LakShip (unofficial). Confirm times at the port." Deployed with verify_jwt = false;
// auth is the same Vault-held token the storage cleanup uses.
import { createClient } from "npm:@supabase/supabase-js@2";

const CHANNEL = "lakport";
const MAX_PAGES_FIRST_RUN = 10; // about 3 days of posts
const MAX_PAGES = 4;
const MINICOY = /\b(MCY|MINICOY|MALIKU)\b/i;
const SCHEDULE = /(sch?e?d[ue]le|shedule|programme|program)/i;

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });

function decode(s: string): string {
  return s
    .replace(/&#x([0-9a-f]+);/gi, (_, h) => String.fromCodePoint(parseInt(h, 16)))
    .replace(/&#(\d+);/g, (_, d) => String.fromCodePoint(parseInt(d, 10)))
    .replace(/&quot;/g, '"').replace(/&#39;|&apos;/g, "'")
    .replace(/&lt;/g, "<").replace(/&gt;/g, ">").replace(/&nbsp;/g, " ").replace(/&amp;/g, "&");
}

function toText(htmlPart: string): string {
  return decode(
    htmlPart.replace(/<br\s*\/?>/gi, "\n").replace(/<[^>]+>/g, ""),
  ).replace(/[ \t]+\n/g, "\n").replace(/\n{3,}/g, "\n\n").trim();
}

type Post = { id: number; posted_at: string; body: string; doc_title: string | null };

function parse(page: string): Post[] {
  const out: Post[] = [];
  const parts = page.split('<div class="tgme_widget_message_wrap').slice(1);
  for (const m of parts) {
    const id = m.match(new RegExp(`data-post="${CHANNEL}/(\\d+)"`));
    const time = m.match(/<time datetime="([^"]+)"/);
    if (!id || !time) continue;
    const text = m.match(/class="tgme_widget_message_text[^"]*"[^>]*>([\s\S]*?)<\/div>/);
    const doc = m.match(/tgme_widget_message_document_title[^>]*>([\s\S]*?)</);
    out.push({
      id: Number(id[1]),
      posted_at: time[1],
      body: text ? toText(text[1]).slice(0, 4000) : "",
      doc_title: doc ? decode(doc[1]).trim().slice(0, 200) : null,
    });
  }
  return out;
}

async function fetchPage(before?: number): Promise<string> {
  const url = `https://t.me/s/${CHANNEL}` + (before ? `?before=${before}` : "");
  const res = await fetch(url, { headers: { "User-Agent": "MinicoyConnect/1.0 (community app; ship times for Minicoy)" } });
  if (!res.ok) throw new Error(`Telegram preview returned ${res.status}`);
  return await res.text();
}

Deno.serve(async (req) => {
  const db = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const token = req.headers.get("x-cleanup-token") ?? "";
  const { data: ok, error: authError } = await db.rpc("cleanup_token_ok", { token });
  if (authError) return json({ error: "auth check failed" }, 500);
  if (ok !== true) return json({ error: "forbidden" }, 403);

  const { data: last } = await db.from("ship_updates").select("id").order("id", { ascending: false }).limit(1);
  const lastId: number = last && last.length ? Number(last[0].id) : 0;
  const maxPages = lastId === 0 ? MAX_PAGES_FIRST_RUN : MAX_PAGES;

  const keep: Record<string, unknown>[] = [];
  let before: number | undefined;
  let pages = 0;
  let seen = 0;
  try {
    while (pages < maxPages) {
      const posts = parse(await fetchPage(before));
      pages++;
      if (posts.length === 0) break;
      seen += posts.length;
      for (const p of posts) {
        if (p.id <= lastId) continue;
        const mentions = MINICOY.test(p.body) || (p.doc_title !== null && MINICOY.test(p.doc_title));
        const isSchedule = p.doc_title !== null && SCHEDULE.test(p.doc_title);
        if (!mentions && !isSchedule) continue;
        keep.push({ ...p, is_schedule: isSchedule, mentions_minicoy: mentions });
      }
      const oldest = Math.min(...posts.map((p) => p.id));
      if (oldest <= lastId) break;
      before = oldest;
      await new Promise((r) => setTimeout(r, 800)); // be gentle with Telegram
    }
  } catch (e) {
    // Save what we have; the next run picks up the rest.
    if (keep.length === 0) return json({ error: String(e), pages }, 502);
  }

  if (keep.length > 0) {
    const { error } = await db.from("ship_updates").upsert(keep, { onConflict: "id", ignoreDuplicates: true });
    if (error) return json({ error: error.message }, 500);
  }
  return json({ pages, seen, stored: keep.length, lastId });
});
