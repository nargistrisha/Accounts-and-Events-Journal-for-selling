# Daily Expenses and Events Journal

Money tracker, events journal and a household help register (attendance, payments, planner). One HTML file, installable as an app.

## Use it online / install as an app (GitHub Pages)
After enabling Pages (Settings > Pages > Deploy from a branch > `main` / root), open
`https://YOUR-USERNAME.github.io/YOUR-REPO/` in Chrome or Edge and choose **Install app**.
Works on Windows and Android. Data stays on your own device (browser storage); it is not stored in this repo.

## Get the Windows .exe and Android .apk
Actions tab > **Build Windows installer** and **Build Android APK** > Run workflow (each separately). When it finishes, download
`windows-installer` and `android-apk` from the run's Artifacts. Pushing a tag such as `v1.0` also
publishes both files under Releases.

## Updating
Edit `index.html` in the repo root and commit. In `sw.js` change `VERSION` (`v1` to `v2`) so installed copies refresh.
The Windows and Android builds copy the root files automatically.

## Money module (expenses and income)
Open the app and switch to **Money** at the top. It records daily expenses and income across Cash, Debit Card,
Bank Account and All Accounts, with a dashboard, reports and settings.

**Your data is not in this repository.** Keep `expense-data.json` (your imported transactions) private. Do not commit it.
To load it on a device: Settings > Import and reset > choose the file.
Use Settings > Backup and restore regularly. The Help Register's payments and journal amounts are counted as expenses
(switch this off in Settings > Payments from the Help Register).

## Navigation
The app opens on **Money**. Buttons: Money, Events Journal (Journal, Planner), Household (Attendance, Payments, People),
Holiday, Reports (Money, Household) and Settings (Money, Household).

## Sync and backup through Google sign-in
Settings > Google account, sync and backup > **Sign in with Google**. The app keeps Household, Money and the dated backups in
its own hidden folder in the person's Google Drive (permission `drive.appdata`, no other Drive file is visible). No script and no
keys to paste. The header **Sync** button syncs Household, Money, or both. For the one-time developer setup (Google Cloud
project and client IDs) follow `SETUP-GOOGLE-SIGNIN.md`. The old Apps Script files are kept in `legacy-apps-script/` only for reference.

## Trial, watermark and subscriptions
See `LICENSING.md` and `SETUP-LICENCE-SERVER.md`.

## Updating the installed Android app
Builds are signed with a private key kept in GitHub Secrets (see android/BUILD-ANDROID.txt), so a new APK installs over the old one and keeps your data. The icon words come from icon-config.json.


## Backup and restore (one option)
Settings > "Backup and restore (Money + Household)": choose Money + Household, Money only or Household only; saved to
Google Drive (hidden app folder) or to the phone/computer, and restored in one go. On Android, files are saved in
Downloads > Help Register.

## Icons
Settings > Categories > Edit > Choose... offers 1,400+ built-in emoji and a search of 200,000+ modern icons from open icon sets
(Lucide, Tabler, Phosphor, Material, Fluent and more) through the Iconify website. Chosen icons are saved inside the app and work offline.
