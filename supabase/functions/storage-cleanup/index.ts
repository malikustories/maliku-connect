// Minicoy Connect: removes files that the database has queued for deletion (unsent chat media,
// deleted post photos, replaced avatars, orphaned uploads). Called every few minutes by pg_cron.
// Auth: a shared token kept in Supabase Vault; the queue itself only ever contains files that
// nothing references, and every claim re-checks that. Deployed with verify_jwt = false.
import { createClient } from "npm:@supabase/supabase-js@2";

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });

Deno.serve(async (req) => {
  const db = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, {
    auth: { persistSession: false, autoRefreshToken: false },
  });

  const token = req.headers.get("x-cleanup-token") ?? "";
  const { data: ok, error: authError } = await db.rpc("cleanup_token_ok", { token });
  if (authError) return json({ error: "auth check failed" }, 500);
  if (ok !== true) return json({ error: "forbidden" }, 403);

  let removed = 0;
  let failed = 0;
  for (let round = 0; round < 5; round++) {
    const { data: items, error } = await db.rpc("cleanup_claim", { max_items: 200 });
    if (error) return json({ error: error.message, removed, failed }, 500);
    if (!items || items.length === 0) break;

    const byBucket = new Map<string, { id: number; path: string }[]>();
    for (const it of items as { id: number; bucket: string; path: string }[]) {
      const list = byBucket.get(it.bucket) ?? [];
      list.push({ id: it.id, path: it.path });
      byBucket.set(it.bucket, list);
    }

    const done: number[] = [];
    const bad: number[] = [];
    let lastError: string | null = null;
    for (const [bucket, list] of byBucket) {
      // Storage accepts up to 1000 paths per call; files that are already gone are not an error.
      const { error: rmError } = await db.storage.from(bucket).remove(list.map((x) => x.path));
      if (rmError) {
        bad.push(...list.map((x) => x.id));
        lastError = `${bucket}: ${rmError.message}`;
      } else {
        done.push(...list.map((x) => x.id));
      }
    }
    removed += done.length;
    failed += bad.length;
    const { error: reportError } = await db.rpc("cleanup_report", {
      done_ids: done,
      failed_ids: bad,
      error: lastError,
    });
    if (reportError) return json({ error: reportError.message, removed, failed }, 500);
    if (items.length < 200) break;
  }
  return json({ removed, failed });
});
