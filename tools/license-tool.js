#!/usr/bin/env node
/* Licence keys for Daily Expenses and Events Journal. Needs only Node.js (https://nodejs.org). Works offline.
 *
 *   node tools/license-tool.js init                       make your private/public key pair (ONCE)
 *   node tools/license-tool.js issue --name "Ravi Kumar" --device 1A2B-3C4D-5E6F-7A8B --plan yearly     key for ONE device, 1 year
 *   node tools/license-tool.js issue --name "Ravi Kumar" --device 1A2B-3C4D-5E6F-7A8B --plan lifetime   key for ONE device, never expires
 *   node tools/license-tool.js issue --name "Ravi" --device ... --days 45 [--start 2027-01-15]     any number of days
 *   (the Device ID is shown in the app on the trial-ended page and in Settings > Subscription; buyers send it to you)
 *   node tools/license-tool.js verify HR1.xxxx.yyyy       check a key
 *   node tools/license-tool.js list                       show the keys you have issued
 *
 * Keep license-private.json SECRET and backed up. Anyone who has it can make free keys.
 * If you lose it you cannot issue renewals for the existing public key.
 */
const fs = require('fs'), path = require('path'), crypto = require('crypto');
const ROOT = path.resolve(__dirname, '..');
const PRIV = process.env.LICENSE_PRIVATE_FILE || path.join(ROOT, 'license-private.json');
const TPRIV = process.env.TRIAL_PRIVATE_FILE || path.join(ROOT, 'trial-private.json');   // signs free-trial tokens; this copy goes to your licence server
const LOG = path.join(ROOT, 'license-issued.csv');
const b64u = b => Buffer.from(b).toString('base64url');
const arg = (n) => { const i = process.argv.indexOf('--' + n); return i > 0 ? process.argv[i + 1] : undefined; };
const iso = d => d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0');
const cmd = process.argv[2];

function loadPriv() {
  if (!fs.existsSync(PRIV)) { console.error('No license-private.json yet. Run:  node tools/license-tool.js init'); process.exit(1); }
  return JSON.parse(fs.readFileSync(PRIV, 'utf8'));
}
function pubKeyObj(pubJwk) { return crypto.createPublicKey({ key: pubJwk, format: 'jwk' }); }
function verifyKey(key, pubJwk) {
  const m = /^HR1\.([A-Za-z0-9_-]+)\.([A-Za-z0-9_-]+)$/.exec(String(key || '').replace(/\s+/g, ''));
  if (!m) throw new Error('Not a licence key');
  const ok = crypto.verify('sha256', Buffer.from(m[1], 'base64url'), { key: pubKeyObj(pubJwk), dsaEncoding: 'ieee-p1363' }, Buffer.from(m[2], 'base64url'));
  if (!ok) throw new Error('Signature is not valid');
  return JSON.parse(Buffer.from(m[1], 'base64url').toString('utf8'));
}

if (cmd === 'init') {
  if (fs.existsSync(PRIV) && fs.existsSync(TPRIV)) { console.error('license-private.json and trial-private.json already exist. Not overwriting. Delete them only if you really want NEW key pairs (old keys and trials will stop working).'); process.exit(1); }
  const mk = (file) => {
    const { publicKey, privateKey } = crypto.generateKeyPairSync('ec', { namedCurve: 'P-256' });
    const pub = publicKey.export({ format: 'jwk' }), priv = privateKey.export({ format: 'jwk' });
    const P = { kty: pub.kty, crv: pub.crv, x: pub.x, y: pub.y };
    fs.writeFileSync(file, JSON.stringify({ private: priv, public: P }, null, 2), { mode: 0o600 });
    return { P, priv };
  };
  let paid, trial;
  if (!fs.existsSync(PRIV)) paid = mk(PRIV); else paid = { P: JSON.parse(fs.readFileSync(PRIV, 'utf8')).public };
  if (!fs.existsSync(TPRIV)) trial = mk(TPRIV); else { const j = JSON.parse(fs.readFileSync(TPRIV, 'utf8')); trial = { P: j.public, priv: j.private }; }
  console.log('Created your key files (KEEP BOTH SECRET AND BACKED UP):\n  ' + PRIV + '\n  ' + TPRIV + '\n');
  console.log('1) In index.html, LICENSE SETTINGS block, replace  pub:null  with:\n');
  console.log('pub:' + JSON.stringify(paid.P) + ',\n');
  console.log('2) In the same block, replace  pubTrial:null  with:\n');
  console.log('pubTrial:' + JSON.stringify(trial.P) + ',\n');
  if (trial.priv) {
    console.log('3) For your licence server, create a secret named TRIAL_PRIVATE_JWK with exactly this value (one line):\n');
    console.log(JSON.stringify(trial.priv) + '\n');
  }
  console.log('The trial key is separate from your paid-key file on purpose: if the server were ever hacked, nobody could make paid keys.');
} else if (cmd === 'issue') {
  const k = loadPriv(), name = arg('name');
  if (!name) { console.error('Add --name "Customer Name"'); process.exit(1); }
  const device = String(arg('device') || '').toUpperCase().trim();
  if (!/^[0-9A-F]{4}(-[0-9A-F]{4}){3}$/.test(device)) { console.error('Add --device XXXX-XXXX-XXXX-XXXX (the Device ID the buyer sees in the app, 4 groups of 4 letters/digits)'); process.exit(1); }
  const plan = arg('plan') || 'custom';
  let days = Number(arg('days'));
  if (!days) days = plan === 'monthly' ? 31 : plan === 'yearly' ? 366 : 0;
  if (!days && plan !== 'lifetime') { console.error('Add --plan yearly, --plan lifetime, or --days N'); process.exit(1); }
  const start = arg('start') ? new Date(arg('start') + 'T00:00:00') : new Date();
  const end = plan === 'lifetime' ? new Date('2099-12-31T00:00:00') : new Date(start);
  if (plan !== 'lifetime') end.setDate(end.getDate() + days - 1);
  const payload = { v: 1, n: name, p: plan, s: iso(start), x: iso(end), id: crypto.randomBytes(4).toString('hex'), d: device };
  const body = Buffer.from(JSON.stringify(payload));
  const sig = crypto.sign('sha256', body, { key: crypto.createPrivateKey({ key: k.private, format: 'jwk' }), dsaEncoding: 'ieee-p1363' });
  const key = 'HR1.' + b64u(body) + '.' + b64u(sig);
  if (!fs.existsSync(LOG)) fs.writeFileSync(LOG, 'issued,id,name,plan,start,expires,device,note\n');
  fs.appendFileSync(LOG, [iso(new Date()), payload.id, '"' + name.replace(/"/g, '""') + '"', plan, payload.s, payload.x, device, '"' + (arg('note') || '').replace(/"/g, '""') + '"'].join(',') + '\n');
  console.log('Licence for', name, 'on device', device, '(' + plan + ') valid ' + payload.s + ' to ' + payload.x + '\n');
  console.log(key + '\n');
  console.log('Send this whole key to the customer. It works ONLY on that device. It is also logged in license-issued.csv');
} else if (cmd === 'verify') {
  const k = loadPriv();
  try { console.log('GENUINE:', verifyKey(process.argv[3], k.public)); } catch (e) { console.log('NOT VALID:', e.message); process.exit(2); }
} else if (cmd === 'list') {
  console.log(fs.existsSync(LOG) ? fs.readFileSync(LOG, 'utf8') : 'No keys issued yet.');
} else {
  console.log(fs.readFileSync(__filename, 'utf8').split('*/')[0].replace('#!/usr/bin/env node\n/*', '').trim());
}
