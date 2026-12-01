package com.householdhelp.register;

import android.content.Context;
import android.os.SystemClock;
import android.provider.Settings;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONObject;

/**
 * The free-trial timer with anti-cheat logic. It only ever moves FORWARD.
 *
 * How it counts "used" trial time:
 *  - Same phone start-up (boot): it trusts the phone's monotonic clock (elapsedRealtime), which the user can not change.
 *    If the wall clock disagrees with it by more than 10 minutes, the clock was changed: the change is ignored and a strike is recorded.
 *  - After a restart: only the wall clock is available. A clock set BACK adds nothing (and is a strike); it never adds extra time.
 *  - When the phone is online, it reads the real time from a Google server's HTTP "Date" header. The trial can then never
 *    show fewer days used than (real time - start), which defeats "switch off, set the clock back, switch on".
 *  - 3 strikes lock the trial until one honest online time check succeeds (then strikes reset).
 * Everything is kept in SecureStore (Keystore-encrypted), so the numbers can not be edited by hand.
 * Limit: clearing the app's data or reinstalling removes this local record. The optional trial server in the web code covers that.
 */
final class TrialGuard {
    private static final long TOL = 10 * 60 * 1000L, DAY = 86400000L, RECHECK = 6 * 3600000L;
    private final SecureStore st;
    private final Context ctx;
    private volatile boolean checking = false;

    TrialGuard(Context c, SecureStore s) { ctx = c.getApplicationContext(); st = s; }

    private int boot() { try { return Settings.Global.getInt(ctx.getContentResolver(), "boot_count", -1); } catch (Exception e) { return -1; } }

    synchronized String state() {
        long wall = System.currentTimeMillis(), el = SystemClock.elapsedRealtime();
        int boot = boot();
        JSONObject j = null;
        String raw = st.get("trial");
        try { if (raw != null) j = new JSONObject(raw); } catch (Exception e) { j = null; }
        try {
            if (j == null) {                                   // first run
                j = new JSONObject().put("start", wall).put("used", 0L).put("wall", wall).put("el", el)
                    .put("boot", boot).put("strikes", 0).put("trusted", 0L).put("chk", 0L);
            } else {
                long lastWall = j.getLong("wall"), lastEl = j.getLong("el"), used = j.getLong("used");
                int lastBoot = j.getInt("boot"), strikes = j.getInt("strikes");
                boolean same = boot != -1 && boot == lastBoot && el >= lastEl;
                long dWall = wall - lastWall, add;
                if (same) {
                    add = el - lastEl;
                    if (Math.abs(dWall - add) > TOL) strikes++;   // the date or time was changed
                } else {
                    if (dWall < 0) { strikes++; add = 0; }         // clock set back across a restart: no extra time
                    else add = dWall;
                }
                used += Math.max(0, add);
                long trusted = j.optLong("trusted", 0L);          // last real time seen online (ms)
                if (trusted > 0) {
                    long start = j.getLong("start");
                    used = Math.max(used, trusted - start);        // can never be less than the real time that passed
                }
                j.put("used", used).put("wall", wall).put("el", el).put("boot", boot).put("strikes", strikes);
            }
            st.put("trial", j.toString());
            long chk = j.optLong("chk", 0L);
            if (wall - chk > RECHECK || wall < chk) syncTime();
            JSONObject out = new JSONObject()
                .put("used", j.getLong("used")).put("start", j.getLong("start"))
                .put("strikes", j.getInt("strikes"))
                .put("locked", j.getInt("strikes") >= 3)
                .put("trusted", j.optLong("trusted", 0L) > 0);
            return out.toString();
        } catch (Exception e) {
            return "{\"used\":0,\"locked\":false,\"error\":true}";
        }
    }

    /** Reads the real time from the HTTP Date header of a Google server, off the main thread. */
    void syncTime() {
        if (checking) return;
        checking = true;
        new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL("https://www.gstatic.com/generate_204").openConnection();
                c.setRequestMethod("HEAD"); c.setConnectTimeout(8000); c.setReadTimeout(8000);
                c.getResponseCode();
                long t = c.getDateField("Date", 0L);
                if (t > 0) record(t);
            } catch (Exception e) { /* offline: try again later */ }
            checking = false;
        }).start();
    }

    private synchronized void record(long realNow) {
        try {
            String raw = st.get("trial");
            if (raw == null) return;
            JSONObject j = new JSONObject(raw);
            long wall = System.currentTimeMillis();
            long start = j.getLong("start"), used = j.getLong("used");
            int strikes = j.getInt("strikes");
            if (Math.abs(wall - realNow) > DAY) strikes++;         // the phone's date is more than a day wrong
            else if (strikes > 0) strikes = 0;                      // an honest online check clears old strikes
            if (realNow > start) used = Math.max(used, realNow - start);
            j.put("trusted", realNow).put("chk", wall).put("used", used).put("strikes", Math.min(strikes, 3));
            st.put("trial", j.toString());
        } catch (Exception e) { }
    }
}
