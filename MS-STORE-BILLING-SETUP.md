# Microsoft Store build: trial, Yearly ₹299 and Lifetime ₹799 through the Store

## How it works
- The app is **free to download** from the Microsoft Store and starts the 14-day trial (the trial server, `SETUP-LICENCE-SERVER.md`, remembers the PC so a reinstall cannot restart it).
- On day 15 the app shows **Yearly ₹299 / year** and **Lifetime ₹799 once**. Tapping a button opens **the Microsoft Store's own purchase window**. Microsoft collects the money; you issue no keys.
- Every time the app opens (and when you tap *Restore purchase*) it asks the Store what the person owns and unlocks if `journal_lifetime_unlock` or an active `journal_yearly_premium` is found. The answer is cached encrypted so it also works offline (Lifetime stays unlocked; Yearly is trusted offline for 10 days).
- How the app talks to the Store: the Store build contains a small helper program, `StoreHelper.exe` (source in `windows/store-helper/`, built by the workflow with .NET 8). Electron starts it, and it uses Microsoft's `Windows.Services.Store` API.
- The direct-download Windows installer has no Store identity, so it keeps the UPI + licence-key flow (`LICENSING.md`).

## One-time setup in Partner Center
1. Make the app submission as in `PUBLISH-TO-STORES.md` (Free price).
2. **Add-ons** (left menu of your app > *Add-ons* > *Create new add-on*):
   - **Durable**: Product ID **`journal_lifetime_unlock`** (exactly). Price **₹799** (set the India market price). Fill the Store listing text ("Lifetime unlock") and submit.
   - **Subscription**: Product ID **`journal_yearly_premium`** (exactly). Billing period **1 year**, price **₹299**, **no free-trial period** (the app has its own). Fill the listing and submit.
   - Add-ons must be published (certified) before the Store sells them.
3. Build the Store package with the *Build Windows package for Microsoft Store* workflow (it now also builds the helper) and upload it with the submission. Do **not** tick the "third-party purchase" checkbox for this build: payments go through the Store.
4. Testing is only possible after the app is published: Microsoft says trials and purchases need the Store version of the app downloaded to the test PC. Publish to a limited audience first, install from the Store, and buy the add-ons with a test or real account (refund yourself afterwards if needed).

## Known limits
- I could not build or run the helper or the Windows build here. If the workflow fails at *Build the Microsoft Store purchase helper*, send me the error.
- The helper is started by the Electron app and must run with the app's Store identity. Microsoft's documentation says packaged desktop apps' child processes inherit the package; if purchases return "could not reach the Store" after publishing, tell me and I will switch to a different approach.
- Elevated (run-as-administrator) apps cannot make Store purchases.
- Microsoft keeps a fee on sales; check the current rate in Partner Center.
