const ASSETLINKS = "[{\"relation\":[\"delegate_permission/common.handle_all_urls\"],\"target\":{\"namespace\":\"android_app\",\"package_name\":\"com.stuntyy.ourplanner\",\"sha256_cert_fingerprints\":[\"FC:79:70:EF:A2:67:38:56:A6:C0:F9:66:D7:4A:AE:E8:AC:78:63:56:13:70:90:4F:2F:25:E9:80:D7:56:CC:7B\"]}}]";
// Our Planner — Cloudflare Worker: static app assets (web/public) + sync API on D1.
// Bindings: D1 database as DB, static assets as ASSETS, secret PASSCODE (household passcode).
const COLS = new Set(["events", "todos", "bills", "wishes", "paid", "saves", "config"]);
const ID_RE = /^[\w.~:@+-]{1,200}$/;
let ready = false;
const tries = new Map();
const json = (o, s = 200) => new Response(JSON.stringify(o), { status: s, headers: { "content-type": "application/json", "cache-control": "no-store" } });
function same(a, b) { a = String(a); b = String(b); let d = a.length ^ b.length; for (let i = 0; i < Math.max(a.length, b.length); i++) d |= (a.charCodeAt(i) || 0) ^ (b.charCodeAt(i) || 0); return d === 0; }
async function setup(env) {
  if (ready) return;
  await env.DB.batch([
    env.DB.prepare("CREATE TABLE IF NOT EXISTS docs (col TEXT NOT NULL, id TEXT NOT NULL, body TEXT NOT NULL, updated INTEGER NOT NULL, PRIMARY KEY (col, id))"),
    env.DB.prepare("CREATE TABLE IF NOT EXISTS meta (k TEXT PRIMARY KEY, v INTEGER NOT NULL)"),
    env.DB.prepare("INSERT OR IGNORE INTO meta (k, v) VALUES ('v', 0)")
  ]);
  ready = true;
}
const version = async env => (await env.DB.prepare("SELECT v FROM meta WHERE k='v'").first("v")) || 0;
const bump = env => env.DB.prepare("UPDATE meta SET v = v + 1 WHERE k='v'");
async function api(req, env, url) {
  if (!env.PASSCODE) return json({ error: "PASSCODE secret is not set" }, 500);
  if (!env.DB) return json({ error: "D1 database is not bound as DB" }, 500);
  const path = url.pathname;
  if (path === "/api/login" && req.method === "POST") {
    const ip = req.headers.get("cf-connecting-ip") || "x", now = Date.now();
    const t = (tries.get(ip) || []).filter(x => now - x < 60000);
    if (t.length >= 8) return json({ error: "slow down" }, 429);
    let code = ""; try { code = (await req.json()).code || ""; } catch (e) {}
    if (same(code, env.PASSCODE)) { tries.delete(ip); return json({ ok: true }); }
    t.push(now); tries.set(ip, t); return json({ error: "wrong passcode" }, 401);
  }
  const auth = (req.headers.get("authorization") || "").replace(/^Bearer\s+/i, "");
  if (!auth || !same(auth, env.PASSCODE)) return json({ error: "unauthorized" }, 401);
  await setup(env);
  if (path === "/api/all" && req.method === "GET") {
    const v = await version(env);
    if (String(v) === url.searchParams.get("v")) return json({ v, same: true });
    const { results } = await env.DB.prepare("SELECT col, id, body FROM docs").all();
    const cols = {};
    for (const r of results) { (cols[r.col] = cols[r.col] || []).push({ id: r.id, body: JSON.parse(r.body) }); }
    return json({ v, cols });
  }
  const m = path.match(/^\/api\/doc\/([a-z]+)\/([^/]+)$/);
  if (m) {
    const col = m[1], id = decodeURIComponent(m[2]);
    if (!COLS.has(col) || !ID_RE.test(id)) return json({ error: "bad path" }, 400);
    if (req.method === "PUT") {
      const text = await req.text();
      if (text.length > 200000) return json({ error: "too large" }, 413);
      let body; try { body = JSON.parse(text); } catch (e) { return json({ error: "bad json" }, 400); }
      if (!body || typeof body !== "object" || Array.isArray(body)) return json({ error: "bad body" }, 400);
      await env.DB.batch([
        env.DB.prepare("INSERT INTO docs (col, id, body, updated) VALUES (?1, ?2, ?3, ?4) ON CONFLICT(col, id) DO UPDATE SET body = excluded.body, updated = excluded.updated").bind(col, id, JSON.stringify(body), Date.now()),
        bump(env)
      ]);
      return json({ v: await version(env) });
    }
    if (req.method === "DELETE") {
      await env.DB.batch([env.DB.prepare("DELETE FROM docs WHERE col = ?1 AND id = ?2").bind(col, id), bump(env)]);
      return json({ v: await version(env) });
    }
  }
  return json({ error: "not found" }, 404);
}
export default {
  async fetch(req, env) {
    const url = new URL(req.url);
    try {
      if (url.pathname.startsWith("/api/")) return await api(req, env, url);
      if (url.pathname === "/.well-known/assetlinks.json") return new Response(ASSETLINKS, { headers: { "content-type": "application/json" } });
      return env.ASSETS.fetch(req);
    } catch (e) {
      return json({ error: "server error" }, 500);
    }
  }
};
