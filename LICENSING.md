# Free trial, watermark and licence keys (direct download and Windows)

> The **Google Play** build uses Google Play Billing (`PLAY-BILLING-SETUP.md`) and the **Microsoft Store** build uses Microsoft's in-app purchase (`MS-STORE-BILLING-SETUP.md`). This page covers only the **direct-download APK and Windows installer**, which use UPI and licence keys.

Plans: **Yearly ₹299** and **Lifetime ₹799**.

How it works:
- **Trial:** on first start (internet needed once) the app asks your small trial server for a 14-day trial tied to the **Device ID**. The server keeps the first start date, so clearing data or reinstalling cannot restart it. Set it up with `SETUP-LICENCE-SERVER.md`.
- The trial shows the watermark phrase and a "Free trial · N days left" pill. When it ends, a full-screen page shows the buyer's **Device ID**, your UPI ID/QR, the two prices and a licence-key box. Records stay safe on the device and "Save my data to a file" is always available.
- **Paid keys are tied to one device.** The buyer sends you payment proof **and the Device ID**. You issue a key for that ID. The same key typed into any other phone or PC is refused, so it cannot be shared.
- Yearly keys carry an expiry date. After expiry there are 3 grace days, then the payment page returns. A renewal is a new key for the same Device ID. A Lifetime key never expires.
- During the trial, sync, backup and restore (Google Drive **and** files on the device) are locked; they unlock with any valid paid key. (On the day-15 screen the person can still save their data to a file, so records are never trapped.)
- **One purchase, both apps:** a Google Play or Microsoft Store purchase unlocks the direct-download apps too (see below). Licence keys are tied to one device and do not travel.
- The browser (GitHub Pages) version has no Device ID, so once licensing is on it shows "Please use the app". Set `allowWeb:true` only if you want it usable for free. You may also remove `deploy-web.yml` if you do not want the web copy online at all.

## One-time setup (you)
1. Do `SETUP-LICENCE-SERVER.md` (keys, Cloudflare worker, the `LIC` values).
2. **Edit the `LIC` block** in `index.html` (search `LICENSE SETTINGS`): `pub`, `pubTrial`, `server`, `upi`, `payee`, `prices`, `email`, `whatsapp`, `phrase`, `trialDays` (14).
3. **QR code:** save your UPI QR picture as `icons/upi-qr.png`. The build already copies the `icons` folder.
4. Rebuild Android and Windows. **Until `pub` is filled in, the app does not enforce anything** (useful for testing).

## Each sale
1. Check the payment arrived in your bank/UPI app.
2. Make sure you have the buyer's **Device ID** (it is in their message; the app's e-mail/WhatsApp link adds it automatically).
3. `node tools/license-tool.js issue --name "Ravi Kumar" --device C334-9579-4BB0-F177 --plan yearly` (or `--plan yearly`, or `--days 45`; add `--start 2027-01-15` for a renewal that begins when the old one ends).
4. Send the printed key (starts with `HR1.`) to the buyer. It is logged in `license-issued.csv` with the device (secret; in `.gitignore`).
5. The buyer pastes it in Settings > Subscription (or on the trial-ended page) and taps Activate.
- `node tools/license-tool.js list` shows keys and devices; `verify <key>` checks one.

## Limits you should know
- A **new device** (new phone, factory reset, new Windows machine id) gets a new Device ID, so its trial starts again and its old key stops working. Handle this by hand: issue a new key for the new ID (consider it a replacement, not a sale).
- Someone who edits the app's code can bypass the checks. This level of protection suits a small paid app.
- The clock-rollback guard only stops the simple "set the date back" trick; the trial dates themselves come from the server.

## Where you may sell what
- **Direct download with UPI (APK, Windows .exe):** allowed.
- **Google Play:** upload only the *Build Android AAB for Google Play* output. That build contains Play Billing and never shows the manual UPI page. Do **not** upload the direct APK.
- **Microsoft Store:** allows your own payment system if you declare it, but apps that take financial information need a company account. Ask before you choose.
- **Microsoft Store:** upload only the *Build Windows package for Microsoft Store* output, which sells through Microsoft's own purchase window (`MS-STORE-BILLING-SETUP.md`).

## Business side (not legal advice)
Selling is a business: you will probably need to keep records of sales, and may need GST registration above the threshold. Ask a qualified accountant. Publish a refund policy and put your name and contact in `privacy-policy.html`.

## One purchase unlocks both apps (Android and Windows)
A purchase made in **either** store unlocks **both** apps, as long as the person signs in with **the same Google account** in both:
1. The app that sees a real store purchase writes a tiny note (`premium.json`: plan, store, email, date) into the person's own hidden Google Drive folder.
2. The other app reads the note when it opens, or when the person taps **"I already bought on my other device"** on the unlock screen, and unlocks. The note also unlocks Drive sync between the two apps.
3. **Lifetime** notes never expire. **Yearly** notes are valid for `crossDays` (default 90) days after the buying app last confirmed the subscription, and are refreshed every time that app opens. If a yearly subscriber uses only the *other* app for more than 90 days, they must open the buying app once.
4. A refund or ended subscription is withdrawn by the buying app the next time it checks online.
- **Limits:** the note is only as trustworthy as the app: someone who edits the app, or who can call the Google Drive API with this app's own credentials, could forge it. For a small paid app this is normal. A server that checks purchases with Google's and Microsoft's APIs would be the stronger version.
- **Needs the same Drive folder in both apps.** Both apps use the same Google OAuth client for exactly this reason (`SETUP-GOOGLE-SIGNIN.md`, which also has a shared-folder test to run before selling). Sync between the two apps depends on it too.
