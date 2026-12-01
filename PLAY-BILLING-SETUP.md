# Google Play build: trial, Yearly ₹299 and Lifetime ₹799

## How the Google Play build works
- **Day 1–14:** free trial with the watermark. Sync, backup and restore are locked, both Google Drive and files on the device (the 🔒 note shows in Settings). Everything else works. On the day-15 screen "Save my data to a file" still works so records are never trapped.
- **Day 15:** a clean screen shows two options: **Yearly ₹299 / year** and **Lifetime ₹799 once**, plus *Restore purchase*. Records are never deleted; "Save my data to a file" stays available.
- **Every launch and every return to the app** the app asks Google Play whether this Google account owns `journal_lifetime_unlock` or an active `journal_yearly_premium`. If yes, everything unlocks (including sync and Drive restore). The answer is cached in encrypted storage so the app also works offline: Lifetime stays unlocked until Play clearly says it is no longer owned (for example, refunded); a yearly subscription is trusted offline for up to 10 days after the last successful check.
- **UPI:** Google Play's checkout in India lets people pay with UPI as well as cards and net banking, so UPI is included without any code of ours. The manual "send me a screenshot" UPI page is **not** shown in the Play build (Play's rules require its own billing for these purchases, and manual UPI inside a Play app would break them).
- **Which build is which** (same code, decided at run time):
  | Build | How it is made | Payment |
  |---|---|---|
  | Google Play (.aab) | workflow *Build Android AAB for Google Play* (passes `-PplayBilling=true`) | Google Play Billing |
  | Direct download (.apk) | workflow *Build Android APK* | UPI + device-bound licence keys (`LICENSING.md`) |
  | Windows (.exe) and Microsoft Store | Windows workflows | UPI + device-bound licence keys |

## Trial timer and anti-cheat (Android, both builds)
The timer lives in `TrialGuard.java`; its values are stored with AES-256 encryption using a key kept in the Android Keystore (`SecureStore.java`). Google's *EncryptedSharedPreferences* library is deprecated, so the same job is done directly with the Keystore.
- It only moves **forward**. On the same phone start-up it trusts the phone's monotonic clock, so changing the date or time gains nothing.
- After a restart, a clock set **back** adds no time and counts as a strike.
- When online it reads the real time from a Google server's HTTP date; used trial time can never be less than real time passed since the start. 
- **3 strikes** show "Check your date and time" until one honest online check succeeds.
- **Limit:** uninstalling or clearing the app's data removes this local record. Switch on the optional trial server (`SETUP-LICENCE-SERVER.md`, fill `server` and `pubTrial` in the `LIC` block) to make the trial survive a reinstall; the app then uses whichever source says fewer days are left.

## One-time setup in Play Console
1. Create the app and upload a first build (internal testing is enough). Products can only be created after an app with the billing permission is uploaded. (The billing library adds the permission itself.)
2. **Monetize > Products > In-app products > Create product**
   - Product ID: **`journal_lifetime_unlock`** (exactly), name "Lifetime unlock", price **₹799**, status *Active*.
3. **Monetize > Products > Subscriptions > Create subscription**
   - Product ID: **`journal_yearly_premium`** (exactly), name "Yearly premium".
   - Add a **base plan**: billing period *Yearly*, auto-renewing, price **₹299**, then *Activate*.
   - Do **not** add a free-trial offer (the app has its own 14-day trial). The app picks the plain paid offer.
4. **Setup > License testing:** add your own Gmail address so you can buy for free while testing, and also set an *Internal testing* track with yourself as tester.
5. **Payments profile** must be complete (bank account, tax details) before real sales.
6. Test on a real phone with the app installed **from the internal testing link** (billing does not work for sideloaded APKs): trial screen, day-15 screen (use `adb` or wait; or temporarily set `trialDays` to 0 in a test build), buy Lifetime with the test account, reinstall and check it comes back, buy/cancel Yearly.

## Things to know
- **Price display:** the app shows the localized prices Google Play returns, so change prices in Play Console, not in the app.
- **No server check of purchases.** The app trusts Google Play's answer on the phone. That is fine for a small app. A rooted phone with a hacked app can fake it; a server-side check with the Play Developer API is the next level if you ever need it.
- **Refunds and cancellations** take effect at the next successful check (every launch, if online).
- **Data safety form:** declare *Purchase history* (processed by Google Play) and *Device or other IDs* (only if you switch the trial server on).
- **Fees:** Google Play keeps a service fee on every sale (see Play Console for the current rate); ₹299 and ₹799 are before it. For tax, ask an accountant.
- I could not run any of this on a phone or build the Play Billing code here. If the Play workflow fails to compile, send me the error text.

## One purchase unlocks both apps
A Play purchase also unlocks the Windows app (and the reverse), when the person signs in with the same Google account in both. Details and limits: the last section of `LICENSING.md`.
