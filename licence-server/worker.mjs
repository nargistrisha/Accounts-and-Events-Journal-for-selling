// Free-trial server for Daily Expenses and Events Journal (Cloudflare Worker).
// It remembers the FIRST time each device asked for a trial and always hands back that same trial,
// so reinstalling the app or clearing its data cannot restart the free trial.
// It stores only: the Device ID (a scrambled code, not a name or phone number), the start date, the platform,
// and a per-day counter for the visitor's network address (to slow down scripted abuse).
//
// Needs (Settings > Bindings / Variables in the Cloudflare dashboard):
//   KV namespace binding   TRIALS
//   Secret                 TRIAL_PRIVATE_JWK   (printed by:  node tools/license-tool.js init)
//   Optional variables     TRIAL_DAYS (default 14), MAX_NEW_PER_IP (default 8 new trials per address per day)

const DAY = 864e5;
const CORS = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Methods': 'POST, GET, OPTIONS',
  'Access-Control-Allow-Headers': 'Content-Type',
  'Access-Control-Max-Age': '86400'
};
const json = (o, s = 200) => new Response(JSON.stringify(o), { status: s, headers: { 'Content-Type': 'application/json', ...CORS } });
const b64u = (buf) => {
  let s = ''; const u = new Uint8Array(buf);
  for (let i = 0; i < u.length; i++) s += String.fromCharCode(u[i]);
  return btoa(s).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
};
const iso = (ms) => new Date(ms).toISOString().slice(0, 10);
let keyCache = null, keyFor = '';
async function signKey(env) {
  if (keyCache && keyFor === env.TRIAL_PRIVATE_JWK) return keyCache;
  keyCache = await crypto.subtle.importKey('jwk', JSON.parse(env.TRIAL_PRIVATE_JWK),
    { name: 'ECDSA', namedCurve: 'P-256' }, false, ['sign']);
  keyFor = env.TRIAL_PRIVATE_JWK;
  return keyCache;
}
// A trial token has the same shape as a paid key (HR1.<payload>.<signature>) but is signed with the separate trial key.
async function makeToken(env, did, start, days) {
  const payload = { v: 1, n: 'trial', p: 'trial', s: iso(start), x: iso(start + (days - 1) * DAY), id: 't' + did.replace(/-/g, '').slice(0, 6).toLowerCase(), d: did };
  const body = new TextEncoder().encode(JSON.stringify(payload));
  const sig = await crypto.subtle.sign({ name: 'ECDSA', hash: 'SHA-256' }, await signKey(env), body);
  return { token: 'HR1.' + b64u(body) + '.' + b64u(sig), payload };
}

export default {
  async fetch(req, env) {
    if (req.method === 'OPTIONS') return new Response(null, { status: 204, headers: CORS });
    const url = new URL(req.url);
    if (req.method === 'GET') return json({ ok: true, service: 'trial-server' });
    if (url.pathname !== '/trial' || req.method !== 'POST') return json({ ok: false, error: 'Not found' }, 404);
    if (!env.TRIALS || !env.TRIAL_PRIVATE_JWK) return json({ ok: false, error: 'Server is not set up yet.' }, 500);
    let b; try { b = await req.json(); } catch (e) { return json({ ok: false, error: 'Bad request' }, 400); }
    const did = String(b.did || '').toUpperCase();
    if (!/^[0-9A-F]{4}(-[0-9A-F]{4}){3}$/.test(did)) return json({ ok: false, error: 'Bad device id' }, 400);
    const days = Math.max(1, Math.min(90, Number(env.TRIAL_DAYS) || 14));
    const k = 'd:' + did;
    let rec = null;
    try { rec = JSON.parse(await env.TRIALS.get(k)); } catch (e) {}
    if (!rec) {
      // A brand-new device. Limit how many new trials one network address can start per day.
      const ip = req.headers.get('CF-Connecting-IP') || 'unknown';
      const ik = 'i:' + ip + ':' + iso(Date.now()), max = Number(env.MAX_NEW_PER_IP) || 8;
      const n = Number(await env.TRIALS.get(ik)) || 0;
      if (n >= max) return json({ ok: false, error: 'Too many new trials from this network today. Try again tomorrow.' }, 429);
      await env.TRIALS.put(ik, String(n + 1), { expirationTtl: 172800 });
      rec = { start: Date.now(), plat: String(b.plat || '').slice(0, 12) };
      await env.TRIALS.put(k, JSON.stringify(rec));
    }
    const t = await makeToken(env, did, rec.start, days);
    return json({ ok: true, token: t.token, start: t.payload.s, end: t.payload.x });
  }
};
