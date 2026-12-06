const { app, BrowserWindow, Menu, shell, session, ipcMain, powerMonitor, nativeImage, safeStorage } = require('electron');
const http = require('http');
const crypto = require('crypto');
const fs = require('fs');
const { execFile } = require('child_process');
const path = require('path');

if (!app.requestSingleInstanceLock()) app.quit();
let win;

// App icon colour (Settings > App icon). Saved in the app's own data folder.
const ICON_NAMES = ['green', 'gold', 'blue', 'orange', 'rose', 'night'];
// Keep the app's saved data where it already is, even though the app name changed (Electron names its data folder after the app).
(function pinUserData() {
  try {
    const base = app.getPath('appData');
    const names = ['My Accounts and Events Journal', 'household-help-register', 'Daily Expenses and Events Journal'];
    for (const n of names) { if (fs.existsSync(path.join(base, n))) { app.setPath('userData', path.join(base, n)); return; } }
    app.setPath('userData', path.join(base, names[0]));
  } catch (e) {}
})();
const iconFile = () => path.join(app.getPath('userData'), 'app-icon.json');
function getIconName() {
  try { const v = JSON.parse(fs.readFileSync(iconFile(), 'utf8')).v; if (ICON_NAMES.includes(v)) return v; } catch (e) {}
  return 'green';
}
function iconImage(v) {
  const f = path.join(__dirname, 'icons', 'variants', 'icon-' + v + '.png');
  const img = nativeImage.createFromPath(fs.existsSync(f) ? f : path.join(__dirname, 'icons', 'icon-512.png'));
  return img.isEmpty() ? null : img;
}
function setIconName(v) {
  if (!ICON_NAMES.includes(v)) return false;
  const img = iconImage(v);
  if (!img) return false;
  try { fs.writeFileSync(iconFile(), JSON.stringify({ v })); } catch (e) { return false; }
  if (win) win.setIcon(img);
  return true;
}

// Windows Hello check (your Windows 11 PIN, fingerprint or face) through the
// built-in Windows.Security.Credentials.UI.UserConsentVerifier API.
const PS = `
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Runtime.WindowsRuntime
[void][Windows.Security.Credentials.UI.UserConsentVerifier,Windows.Security.Credentials.UI,ContentType=WindowsRuntime]
$asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
  $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation\`1' })[0]
function Await($op, $type) {
  $t = $asTask.MakeGenericMethod($type).Invoke($null, @($op))
  [void]$t.Wait(-1)
  $t.Result
}
$a = Await ([Windows.Security.Credentials.UI.UserConsentVerifier]::CheckAvailabilityAsync()) ([Windows.Security.Credentials.UI.UserConsentVerifierAvailability])
if ("$a" -ne 'Available') { Write-Output "UNAVAILABLE:$a"; exit 0 }
$r = Await ([Windows.Security.Credentials.UI.UserConsentVerifier]::RequestVerificationAsync('Unlock Daily Expenses and Events Journal')) ([Windows.Security.Credentials.UI.UserConsentVerificationResult])
Write-Output "RESULT:$r"
`;
const PS_ENC = Buffer.from(PS, 'utf16le').toString('base64');

let verifying = false;
function verifyWindows() {
  return new Promise((resolve) => {
    if (process.platform !== 'win32') return resolve('Windows PIN is only available on Windows.');
    if (verifying) return resolve('');
    verifying = true;
    if (win) { if (win.isMinimized()) win.restore(); win.focus(); }
    execFile('powershell.exe',
      ['-NoProfile', '-NonInteractive', '-ExecutionPolicy', 'Bypass', '-EncodedCommand', PS_ENC],
      { windowsHide: true, timeout: 120000 },
      (err, stdout) => {
        verifying = false;
        if (err) return resolve('Could not open Windows Hello.');
        const out = String(stdout).trim().split(/\r?\n/).pop() || '';
        if (out === 'RESULT:Verified') return resolve(true);
        if (out.startsWith('UNAVAILABLE:'))
          return resolve('Windows Hello is not set up. Open Settings > Accounts > Sign-in options and add a PIN.');
        if (out === 'RESULT:Canceled') return resolve('');
        if (out === 'RESULT:RetriesExhausted') return resolve('Too many wrong tries. Try again later.');
        resolve('Windows could not verify you.');
      });
  });
}

function create() {
  Menu.setApplicationMenu(null);
  win = new BrowserWindow({
    width: 1100, height: 800, minWidth: 380, minHeight: 500,
    icon: iconImage(getIconName()) || path.join(__dirname, 'icons', 'icon-512.png'),
    autoHideMenuBar: true,
    webPreferences: {
      contextIsolation: true,
      nodeIntegration: false,
      preload: path.join(__dirname, 'preload.js')
    }
  });
  win.loadFile('index.html');
  win.webContents.setWindowOpenHandler(({ url }) => { shell.openExternal(url); return { action: 'deny' }; });
  // Allow the weather "use my location" button
  session.defaultSession.setPermissionRequestHandler((wc, perm, cb) => cb(perm === 'geolocation'));
}


// ---- Google sign-in (Drive hidden app folder) -------------------------------
// Opens the system browser, receives the answer on a loopback port (PKCE), and keeps
// the refresh token encrypted with Windows' own protection (safeStorage).
const GSCOPE = 'https://www.googleapis.com/auth/drive.appdata openid email';
function gCfg() {
  try { return JSON.parse(fs.readFileSync(path.join(__dirname, 'google-config.json'), 'utf8')); } catch (e) { return {}; }
}
const gFile = () => path.join(app.getPath('userData'), 'google-auth.bin');
let gTok = null, gAcc = null; // gTok = {refresh,email}; gAcc = {token,exp}
function gLoad() {
  if (gTok) return gTok;
  try {
    const b = fs.readFileSync(gFile());
    gTok = JSON.parse(safeStorage.isEncryptionAvailable() ? safeStorage.decryptString(b) : b.toString('utf8'));
  } catch (e) { gTok = null; }
  return gTok;
}
function gStore(t) {
  gTok = t;
  try {
    if (!t) { fs.rmSync(gFile(), { force: true }); return; }
    const s = JSON.stringify(t);
    fs.writeFileSync(gFile(), safeStorage.isEncryptionAvailable() ? safeStorage.encryptString(s) : Buffer.from(s));
  } catch (e) {}
}
async function gPost(body) {
  const c = gCfg();
  const p = new URLSearchParams(Object.assign({ client_id: c.clientId, client_secret: c.clientSecret || '' }, body));
  const r = await fetch('https://oauth2.googleapis.com/token', { method: 'POST', headers: { 'Content-Type': 'application/x-www-form-urlencoded' }, body: p });
  const j = await r.json().catch(() => ({}));
  if (!r.ok) { const e = new Error(j.error_description || j.error || 'Google refused the request.'); e.code = j.error; throw e; }
  return j;
}
const b64u = (b) => Buffer.from(b).toString('base64').replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
let gBusy = false;
async function gSignIn() {
  const c = gCfg();
  if (!c.clientId) return { ok: false, error: 'Google sign-in is not set up in this build (windows/google-config.json is missing).' };
  if (gBusy) return { ok: false, error: 'Sign-in is already open in your browser.' };
  gBusy = true;
  let srv;
  try {
    const verifier = b64u(crypto.randomBytes(48)), state = b64u(crypto.randomBytes(16));
    const challenge = b64u(crypto.createHash('sha256').update(verifier).digest());
    const code = await new Promise((resolve, reject) => {
      srv = http.createServer((req, res) => {
        const u = new URL(req.url, 'http://127.0.0.1');
        if (u.pathname !== '/cb') { res.writeHead(404); return res.end(); }
        res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8' });
        const err = u.searchParams.get('error');
        res.end('<html><body style="font-family:sans-serif;text-align:center;margin-top:80px"><h2>' +
          (err ? 'Sign-in was cancelled.' : 'Signed in. You can close this tab and go back to the app.') + '</h2></body></html>');
        if (err) reject(new Error('Sign-in was cancelled.'));
        else if (u.searchParams.get('state') !== state) reject(new Error('Sign-in answer did not match.'));
        else resolve(u.searchParams.get('code'));
      });
      srv.on('error', reject);
      srv.listen(0, '127.0.0.1', () => {
        const redirect = 'http://127.0.0.1:' + srv.address().port + '/cb';
        srv.redirect = redirect;
        const q = new URLSearchParams({ client_id: c.clientId, redirect_uri: redirect, response_type: 'code', scope: GSCOPE,
          code_challenge: challenge, code_challenge_method: 'S256', state, access_type: 'offline', prompt: 'consent' });
        shell.openExternal('https://accounts.google.com/o/oauth2/v2/auth?' + q);
      });
      setTimeout(() => reject(new Error('Sign-in took too long. Try again.')), 5 * 60 * 1000);
    });
    const j = await gPost({ code, code_verifier: verifier, grant_type: 'authorization_code', redirect_uri: srv.redirect });
    if (!j.refresh_token) throw new Error('Google did not return a long-term sign-in. Remove the app at myaccount.google.com/permissions and try again.');
    let email = '';
    try { email = JSON.parse(Buffer.from(j.id_token.split('.')[1], 'base64').toString()).email || ''; } catch (e) {}
    if (!email) throw new Error('Could not read your Google email.');
    gStore({ refresh: j.refresh_token, email });
    gAcc = { token: j.access_token, exp: Date.now() + (j.expires_in - 60) * 1000 };
    if (win) { if (win.isMinimized()) win.restore(); win.focus(); }
    return { ok: true, email };
  } catch (e) {
    return { ok: false, error: e.message || String(e) };
  } finally { gBusy = false; if (srv) try { srv.close(); } catch (e) {} }
}
async function gToken(force) {
  const t = gLoad();
  if (!t) return { ok: false, error: 'Please sign in again.' };
  if (!force && gAcc && gAcc.exp > Date.now()) return { ok: true, token: gAcc.token };
  try {
    const j = await gPost({ refresh_token: t.refresh, grant_type: 'refresh_token' });
    gAcc = { token: j.access_token, exp: Date.now() + (j.expires_in - 60) * 1000 };
    return { ok: true, token: gAcc.token };
  } catch (e) {
    if (e.code === 'invalid_grant') { gStore(null); gAcc = null; return { ok: false, error: 'Google access ended. Please sign in again.' }; }
    return { ok: false, error: 'Could not reach Google: ' + e.message };
  }
}
ipcMain.handle('ga:state', () => JSON.stringify({ email: (gLoad() || {}).email || '' }));
ipcMain.handle('ga:signin', () => gSignIn());
ipcMain.handle('ga:token', (e, force) => gToken(!!force));
ipcMain.handle('ga:signout', async () => {
  const t = gLoad();
  if (t) { try { await fetch('https://oauth2.googleapis.com/revoke?token=' + encodeURIComponent(t.refresh), { method: 'POST' }); } catch (e) {} }
  gStore(null); gAcc = null; return { ok: true };
});

// Device id for the licence: Windows' own machine id, so it stays the same after reinstalling the app.
let devId = null;
function deviceId() {
  return new Promise((resolve) => {
    if (devId) return resolve(devId);
    const fallback = () => {
      const f = path.join(app.getPath('userData'), 'device-id.txt');
      try { devId = fs.readFileSync(f, 'utf8').trim(); } catch (e) {}
      if (!devId) { devId = 'r-' + crypto.randomBytes(16).toString('hex'); try { fs.writeFileSync(f, devId); } catch (e) {} }
      resolve(devId);
    };
    if (process.platform !== 'win32') return fallback();
    execFile('reg', ['query', 'HKLM\\SOFTWARE\\Microsoft\\Cryptography', '/v', 'MachineGuid'], { windowsHide: true, timeout: 10000 }, (err, out) => {
      const m = !err && /MachineGuid\s+REG_SZ\s+([0-9a-fA-F-]{16,})/.exec(String(out));
      if (m) { devId = m[1].toLowerCase(); resolve(devId); } else fallback();
    });
  });
}
ipcMain.handle('dev:id', () => deviceId());

// ---- Microsoft Store purchases (Store version only) ----------------------------------------------------------
// The Store build contains StoreHelper.exe (see store-helper/). It asks the Store what the person owns and opens the
// Store's own purchase window. Lifetime stays unlocked until the Store clearly says otherwise; a yearly subscription is
// trusted offline for 10 days after the last successful check. The answer is kept encrypted with Windows (safeStorage).
const IS_STORE = !!process.windowsStore;
const storeExe = () => path.join(process.resourcesPath || __dirname, 'StoreHelper.exe');
const storeCacheFile = () => path.join(app.getPath('userData'), 'store-cache.bin');
function storeCacheGet() {
  try { const b = fs.readFileSync(storeCacheFile()); return JSON.parse(safeStorage.isEncryptionAvailable() ? safeStorage.decryptString(b) : b.toString('utf8')); } catch (e) { return {}; }
}
function storeCachePut(o) {
  try { const s = JSON.stringify(o); fs.writeFileSync(storeCacheFile(), safeStorage.isEncryptionAvailable() ? safeStorage.encryptString(s) : Buffer.from(s)); } catch (e) {}
}
function runStore(args) {
  return new Promise((resolve) => {
    if (!IS_STORE || !fs.existsSync(storeExe())) return resolve({ ok: false, err: 'Microsoft Store is not available in this version.' });
    execFile(storeExe(), args, { windowsHide: true, timeout: 180000 }, (err, out) => {
      if (err) return resolve({ ok: false, err: 'Could not reach the Microsoft Store.' });
      try { resolve(JSON.parse(String(out).trim().split(/\r?\n/).pop())); } catch (e) { resolve({ ok: false, err: 'The Microsoft Store gave an unreadable answer.' }); }
    });
  });
}
let storeLast = { prices: {} };
async function storeState() {
  const r = await runStore(['state']);
  const c = storeCacheGet(), now = Date.now();
  if (r.ok && r.checked) {
    c.lifetime = r.premium === 'lifetime';
    c.yearly = r.premium === 'yearly';
    if (c.yearly) c.subOk = now;
    c.checked = now;
    storeCachePut(c);
  }
  if (r.ok && r.prices && Object.keys(r.prices).length) storeLast.prices = r.prices;
  let premium = '';
  if (c.lifetime) premium = 'lifetime';
  else if (c.yearly && now - (c.subOk || 0) < 10 * 864e5 && now >= (c.subOk || 0) - 864e5) premium = 'yearly';
  return { premium, prices: storeLast.prices, checked: !!(r.ok && r.checked), ready: !!r.ok, err: r.ok ? (r.err || '') : (r.err || '') };
}
ipcMain.on('store:avail', (e) => { e.returnValue = IS_STORE && fs.existsSync(storeExe()); });
ipcMain.handle('store:state', () => storeState());
ipcMain.handle('store:buy', async (e, id) => {
  if (id !== 'journal_lifetime_unlock' && id !== 'journal_yearly_premium') return { ok: false, msg: 'Unknown purchase.' };
  const h = win ? win.getNativeWindowHandle() : null;
  const hwnd = h && h.length >= 8 ? h.readBigUInt64LE(0).toString() : (h && h.length >= 4 ? String(h.readUInt32LE(0)) : '0');
  const r = await runStore(['buy', id, hwnd]);
  return { ok: !!r.ok, status: r.status || '', msg: r.msg || r.err || '' };
});

ipcMain.handle('auth:verify', () => verifyWindows());
ipcMain.on('icon:get', (e) => { e.returnValue = getIconName(); });
ipcMain.handle('icon:set', (e, v) => setIconName(v));

app.whenReady().then(() => {
  create();
  // Lock the app too whenever Windows is locked (Win+L).
  powerMonitor.on('lock-screen', () => { if (win) win.webContents.send('app:lock'); });
});
app.on('second-instance', () => { if (win) { if (win.isMinimized()) win.restore(); win.focus(); } });
app.on('window-all-closed', () => app.quit());
