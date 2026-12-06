# Publishing to Google Play and the Microsoft Store

Checked against the stores' own pages on 1 Dec 2026. Store rules change, so re-read the linked pages when you start.

> **Which build goes where.** **Google Play:** the *Build Android AAB for Google Play* workflow now makes a build with **Google Play Billing** (trial, then Yearly ₹299 or Lifetime ₹799). Set it up with `PLAY-BILLING-SETUP.md`. Never upload the direct APK (it uses manual UPI, which Play does not allow). **Microsoft Store:** the Store build sells through Microsoft's own in-app purchase (`MS-STORE-BILLING-SETUP.md`); do not tick the third-party purchase checkbox for it. The direct installer keeps UPI + keys. Sync now uses Google sign-in; update the Data safety answers below.

## 0. Do these first (both stores)

1. **Fill in `privacy-policy.html`.** Replace `YOUR NAME` and `YOUR-EMAIL@example.com` (3 places). Both stores require a privacy policy link.
2. **Host the policy at a public address.**
   - Easiest: keep this GitHub repository **public**. The *Deploy web app* workflow then publishes the policy at `https://YOUR-USERNAME.github.io/YOUR-REPO/privacy-policy.html` (GitHub Pages: Settings > Pages > Source = GitHub Actions).
   - If you make the repo private, a free GitHub account loses Pages. Put the policy on another free public page (for example Google Sites) and use that address instead.
3. **App name.** The app is called **"Daily Expenses and Events Journal"** (33 characters). That is fine for the Microsoft Store and for the name under the app icon on the phone, but **Google Play's listing title is limited to 30 characters**, so in Play Console use a shorter title such as **"Daily Expenses & Events"** (23 characters). The name inside the app comes from `android/app/src/main/res/values/strings.xml` (Android) and `productName` / `displayName` in `windows/package.json` and `windows/store-build.json` (Windows). In Partner Center reserve the exact name "Daily Expenses and Events Journal"; the Store package must carry the same name.
4. **Take screenshots** from the real apps (see sizes below) and keep the ₹ icon from `icons/icon-512.png`.

---

## 1. Google Play

### What it needs
| Item | Detail |
|---|---|
| Developer account | One-time registration fee (US$25 as far as I know; confirm in Play Console), plus identity verification (ID, phone, address). Can take a few days. |
| Test requirement | **Personal accounts created after 13 Nov 2023:** a closed test with at least **12 testers opted in for 14 continuous days**, then you apply for production access. [Google's page](https://support.google.com/googleplay/android-developer/answer/14151465) |
| Target Android version | New apps and updates must target **Android 16 (API 36)** from 31 Aug 2026. [Google's page](https://support.google.com/googleplay/android-developer/answer/11926878) |
| File | An **app bundle (.aab)**, not an APK. |

### Changes already made in this project
- **New workflow `Build Android AAB for Google Play`** (`build-android-play.yml`): builds `HelpRegister.aab` for API 36 with your existing signing secrets. Your normal APK workflow is unchanged.
- **Back button** now uses Android's current back-gesture API (required when targeting Android 16).
- **Screen edges:** the app keeps its content clear of the status bar, navigation bar and keyboard (Android 15+ draws apps edge-to-edge).
- **Location permission:** only *approximate* location is requested (enough for weather). This makes the Play review easier.
- **Privacy policy** page added, plus Settings > About and privacy > *Read the privacy policy*.

> **Test before you upload.** I could not run the Android 16 build or a phone here. After the workflow succeeds, install a test build on a phone (or ask 1–2 family members) and check: the top and bottom of every screen are not hidden behind the system bars, the keyboard does not cover fields, and the back button/gesture works. If anything looks wrong, send me a screenshot.

### Step by step
1. **Create the developer account** at [play.google.com/console](https://play.google.com/console). Choose *Personal* if you are publishing as yourself. Pay the fee and finish identity verification.
2. **Build the bundle:** GitHub > Actions > *Build Android AAB for Google Play* > Run workflow. Download `HelpRegister.aab` from the run's Artifacts.
   - If it fails, send me the error screenshot. The most likely cause is a build-tool version mismatch, which is quick to fix.
3. **Create the app** in Play Console: name, default language English, *App*, **Free** (the app is free to download; Yearly and Lifetime are in-app purchases), accept the declarations. Then create the two products in `PLAY-BILLING-SETUP.md`.
4. **Play App Signing** (shown when you upload the first bundle). Choose one:
   - **Recommended (simplest):** let Google create and keep the final app-signing key. Your existing key (the one in your GitHub secrets) becomes the *upload key*. Phones that have the sideloaded APK must back up, uninstall, then install from Play (the two use different signatures and cannot update each other).
   - **Alternative:** upload your existing key to Play so installed sideloaded copies can update from Play. This uses Google's PEPK tool and is fiddly; ask me if you want it.
   - Keep the keystore file and passwords safe in both cases.
5. **Fill in "App content"** (Policy > App content). Suggested answers:
   | Question | Answer |
   |---|---|
   | Privacy policy | Your public policy address |
   | Ads | No ads |
   | App access | All functionality is available without logging in (the privacy lock is optional) |
   | Target audience | 18 and over |
   | Content rating | Run the questionnaire honestly: no violence, no user-to-user chat, has in-app purchases (digital items). Expect a low rating. |
   | Financial features | The app records expenses but offers no loans, payments, banking or investments. Select "My app doesn't provide any financial features". Read the form's options before answering. |
   | News / government / health apps | No |
   | Data safety | See the draft below. You are the person declaring, so check each answer. |
6. **Data safety draft** (declare conservatively):
   - Data stays on the device by default; the developer collects nothing.
   - **Approximate location:** optional; sent to Open-Meteo (a third party) only to show weather. Purpose: app functionality. Not used for ads.
   - **Optional Google sync:** if the user signs in with Google, their records go to a hidden app folder in *their own* Google Drive (drive.appdata). Declare it as optional, user-initiated transfer to the user's own account.
   - **Icon search words** are sent to Iconify when the user searches for an icon.
   - Data is encrypted in transit (HTTPS). Users can delete data by clearing app data or uninstalling.
7. **Store listing** (Grow > Store presence > Main store listing):
   - **Title (max 30 characters):** Daily Expenses & Events
   - **Short description (max 80):** Track household help attendance, wages, expenses, income and events.
   - **Full description (draft):** *One private app for your household records. Keep attendance, leave and payments for your household help, plan chores and important dates, write an events journal, and track daily expenses and income across cash, cards, bank and UPI. Works offline. Your data stays on your phone. Optional fingerprint or screen-lock privacy, optional backup to your own Google account, and your choice of app icon colour.*
   - **Category:** Finance or Productivity.
   - **Graphics:** app icon 512×512 PNG (`icons/icon-512.png`), feature graphic 1024×500 PNG, at least 2 phone screenshots (use 4–8).
8. **Testing track first.** Releases > Testing > *Internal testing* (instant, up to 100 testers) to check the upload works. Then Releases > Testing > *Closed testing*: add at least 12 testers' Gmail addresses, share the opt-in link, and keep them opted in for 14 days in a row. They must really install the app. Ask friends and family.
9. **Apply for production** (Dashboard > *Apply for production*) after the 14 days. Answer the form about your test and readiness. Google reviews; this usually takes a few days.
10. **Updates later:** run the AAB workflow again. The version number rises by itself (it is based on the build time), so every upload is accepted.

---

## 2. Microsoft Store

### What it needs
| Item | Detail |
|---|---|
| Developer account | **Free for individuals** since Sept 2025. [Microsoft's announcement](https://blogs.windows.com/windowsdeveloper/2025/09/10/free-developer-registration-for-individual-developers-on-microsoft-store/). Check the sign-up screen for the current price. |
| File | An **MSIX/APPX** package. The Store **signs it for you**, so you do not need to buy a code-signing certificate. (A plain `.exe` installer would need your own paid certificate.) [Microsoft's FAQ](https://learn.microsoft.com/en-us/windows/apps/publish/faq/get-started-with-the-microsoft-store) |
| Review | Up to about 3 business days. |

### Changes already made in this project
- **New workflow `Build Windows package for Microsoft Store`** (`build-windows-store.yml`) with `windows/store-build.json` and `tools/make-store-assets.py` (draws the tile pictures). Your normal installer workflow is unchanged.
- Same privacy policy page and in-app link as Android.

> **Test before you submit.** I could not run a Windows build here. After the workflow succeeds, check the downloaded package behaves like your installed app, especially the **Windows Hello / PIN unlock** and the **app icon change** in Settings. The Store version runs inside Windows' app container, which can change small behaviours. Send me any error.

### Step by step
1. **Register** at [partner.microsoft.com/dashboard](https://partner.microsoft.com/dashboard) as an *Individual* (for a personal project) with a Microsoft account.
2. **Create the product:** Apps and games > *New product* > *MSIX or PWA app*. **Reserve your app name** (it must be unique; reserve it before building).
3. **Copy the identity values:** Product management > *Product identity*. Copy these three values:
   - Package/Identity/**Name**
   - Package/Identity/**Publisher** (starts with `CN=`)
   - Package/Properties/**PublisherDisplayName**
4. **Save them in GitHub:** repo > Settings > Secrets and variables > Actions > **Variables** tab > New repository variable. Create `STORE_IDENTITY_NAME`, `STORE_PUBLISHER`, `STORE_PUBLISHER_DISPLAY_NAME` with those values exactly.
5. **Build:** Actions > *Build Windows package for Microsoft Store* > Run workflow. Download the `.appx` from Artifacts.
6. **Create the submission** in Partner Center:
   - **Pricing and availability:** Free; choose markets.
   - **Properties:** category (Finance or Productivity); **privacy policy URL** (your public address); support contact.
   - **Age ratings:** answer the questionnaire.
   - **Packages:** upload the `.appx`.
   - **Store listings:** the same name, short and long description as above; screenshots (PNG, at least one; 1366×768 or larger works well); app icon/logo (`icons/icon-512.png` resized as asked).
7. **Submit for certification.** You get an email with the result. Once it passes, the listing normally appears within about 15 minutes.
8. **Updates:** run the workflow again, create a new submission, upload the new `.appx`. Before building, raise `"version"` in `windows/package.json` (for example 1.0.0 to 1.0.1); the Store needs each upload to have a higher version.

---

## 3. After you publish

- The Play version and the sideloaded APK have different signatures. Do not keep both installed on one phone.
- Keep the signing keystore and the four GitHub secrets forever. Losing the upload key is recoverable on Play (Google can reset it) but it is a hassle.
- Keep `privacy-policy.html` accurate. If you add a new feature that sends data anywhere, update the policy and the Play Data safety form.
- If you move the repository to private, move the privacy policy to a public page first and update the address in both stores.
