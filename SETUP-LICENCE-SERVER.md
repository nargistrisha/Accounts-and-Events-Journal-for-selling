# One-time setup: the free-trial server (Cloudflare, free plan)

**Why:** the trial must not restart when someone clears the app's data or reinstalls. The server remembers each Device ID's first trial and always returns that same start date. It holds no names, no records and no money details.

**Cost:** the Cloudflare free plan is enough (100,000 requests a day). No card is needed.

You do this once, in the browser, no coding tools.

## 1. Make the keys
On your PC (needs Node.js, <https://nodejs.org>), in the repo folder:

    node tools/license-tool.js init

It prints three things and creates two secret files (`license-private.json`, `trial-private.json`). **Back both files up and never upload them.** They are in `.gitignore`.
1. a `pub:{...}` line, 2. a `pubTrial:{...}` line (both go into `index.html`, step 4 below), 3. a long one-line secret for the server (step 3).

## 2. Create the server
1. Sign up at <https://dash.cloudflare.com/sign-up> (free).
2. **Workers & Pages > Create > Create Worker**. Name it e.g. `hr-licence`, click Deploy.
3. Click **Edit code**, delete the sample, paste the whole content of `licence-server/worker.mjs`, click **Deploy**.
4. **KV storage:** left menu *Storage & Databases > KV > Create namespace* named `TRIALS`.
5. Back in your worker: **Settings > Bindings > Add > KV namespace**, variable name `TRIALS` (capital letters), choose the namespace you made. Save.
6. **Settings > Variables and Secrets > Add** : type **Secret**, name `TRIAL_PRIVATE_JWK`, value = the long one-line secret printed by `init` (starts with `{"kty":"EC"`). Save and deploy.
7. Copy your worker address (looks like `https://hr-licence.YOURNAME.workers.dev`). Open it in a browser: you should see `{"ok":true,"service":"trial-server"}`.

Optional variables: `TRIAL_DAYS` (default 14; the app's own `trialDays` setting is what counts), `MAX_NEW_PER_IP` (default 8 new trials per network address per day).

## 3. Put the values in the app
In `index.html`, find the block `LICENSE SETTINGS` and set:
- `pub:` the pub line from step 1
- `pubTrial:` the pubTrial line from step 1
- `server:` your worker address (no slash at the end)
- also `upi`, `payee`, `prices`, `email`, `phrase` as described in `LICENSING.md`

Rebuild Android and Windows from GitHub.

## 4. Test before selling
1. Install the new build on a phone with internet: it should start a trial ("14 days left").
2. Settings > Apps > clear the app's data (or uninstall and reinstall), open it again: it must still show the **same days left**.
3. In Cloudflare, *KV > TRIALS > View*: you will see one `d:XXXX-...` row per device.
4. To give someone a fresh trial (for example a customer whose phone was replaced), delete their `d:` row.

## Things to know
- **First start needs internet once.** After that the app works fully offline (the trial token is checked on the device).
- Factory-resetting an Android phone changes its Android ID, so it counts as a new device; a new Google-account user profile on the same phone also does. This is rare and normal.
- On Windows the Device ID comes from the machine's own id, so it survives reinstalling the app, but a Windows reinstall that makes a new machine id counts as a new PC.
- Someone who edits the app code could fake Device IDs. That takes skill; the per-address daily limit slows it down. This is the usual level of protection for a small app.
- The privacy policy already describes the Device ID check. Google Play's *Data safety* form (if you ever use Play) must list "Device or other IDs".
