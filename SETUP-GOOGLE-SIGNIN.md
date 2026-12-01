# One-time setup: Google sign-in for sync and backup (ONE client for both apps)

The Android app and the Windows app use the **same** Google OAuth client, so Google treats them as one application and gives them **one shared hidden Drive folder**. That is what makes sync between the phone and the PC (and "one purchase unlocks both") work.

Nothing here costs money.

## 1. Create the project
1. Open <https://console.cloud.google.com/> and create a project (e.g. *Help Register*).
2. **APIs & Services > Library** > search **Google Drive API** > *Enable*.

## 2. Consent screen
1. **APIs & Services > OAuth consent screen** (may be called *Google Auth Platform*) > User type **External**.
2. App name = your app name, support email, developer email. Add your privacy policy link (the public address of `privacy-policy.html`).
3. **Scopes:** add `.../auth/drive.appdata` plus `openid` and `email`. `drive.appdata` is a non-sensitive scope, so no long security review is needed.
4. **Publishing status:** while it says *Testing*, only listed test users can sign in and their sign-in expires after 7 days. Before selling, click **Publish app** (*In production*).

## 3. ONE client ID (type: Desktop app)
**APIs & Services > Credentials > Create credentials > OAuth client ID > Application type: Desktop app.** Name it e.g. *Help Register apps*.
Copy the **Client ID** and **Client secret** into BOTH files (the same values in each):
- `windows/google-config.json`  (`clientId`, `clientSecret`)
- `android/app/src/main/res/values/google_oauth.xml`  (`google_client_id`, `google_client_secret`)

Google says the "secret" of a Desktop-type client is not confidential, but do not publish it widely.

Do **not** create a separate Android-type client. Using a second client is exactly what could split the Drive folder in two.

## How sign-in works (so you can explain it to users)
- **Windows:** the system browser opens Google; Google sends the browser to a temporary address on the same PC (`http://127.0.0.1:<port>`) where the app is listening.
- **Android:** same idea. The app listens briefly on `127.0.0.1`, the system browser opens Google, and the final web page has a **"Tap here to go back to the app"** link. Google officially marks this "loopback" flow as unsupported for *Android-type* clients, but it still works for *Desktop-type* clients, which is what we use. If Google ever blocks it, tell me: the fallback is a web client with a redirect page.

## 4. Build and test (I could not test on real devices)
1. Run the Android and Windows workflows and install the builds.
2. Settings > Google account, sync and backup > *Sign in with Google*. Approve in the browser, tap the link back to the app. The email appears in Settings.
3. **Check that both apps share one folder (do this before selling):** sign in with the same Google account on the phone and the PC. On one, Settings > Back up now (needs an unlocked app: purchase, test purchase, or a test build with no licensing). On the other, Settings > Restore > *Show copies in Drive*. If you see the other device's backup, you are fine.

## Common problems
| Message | Cause |
|---|---|
| "Error 400: invalid_request / redirect_uri" | Client type is not *Desktop app*. |
| "Access blocked: app not verified / not completed verification" | Consent screen still in *Testing* and the user is not on the test list, or not yet published. |
| "Sign-in took too long" (Android) | The phone paused the app while the browser was open (battery saver). Try again; keep the app open and tap the link promptly. |
| "Google did not return a long-term sign-in" | The user already granted access earlier. Remove the app at myaccount.google.com/permissions and sign in again. |
| Sign-in works but sync says "refused access" | Drive API not enabled, or the `drive.appdata` scope missing from the consent screen. |

## Moving existing users from the Apps Script version
Users who synced earlier through their own script must sign in once and use *Back up now*. Their data stays on the device; old script data is not moved automatically.
