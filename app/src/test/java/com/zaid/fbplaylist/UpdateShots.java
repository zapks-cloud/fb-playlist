package com.zaid.fbplaylist;

import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import static org.junit.Assert.*;
import org.junit.Test;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

@Config(sdk = 34, qualifiers = "ar-w360dp-h740dp-xhdpi", application = android.app.Application.class)
public class UpdateShots extends ScreenShots {
    android.app.Dialog pageDlg;   // the update page itself: the newest dialog is the download window once a download starts
    View top() { return (pageDlg != null ? pageDlg : ShadowDialog.getLatestDialog()).getWindow().getDecorView(); }

    static String H64 = "ab".repeat(32);
    static String manifest(int code) { return "{\"versionCode\":" + code + ",\"versionName\":\"7.99.0\",\"apkUrl\":\"https://example.com/a.apk\",\"sha256\":\"" + H64 + "\",\"notes\":\"test notes\"}"; }
    void waitFor(java.util.function.BooleanSupplier c) throws Exception {
        for (int k = 0; k < 250 && !c.getAsBoolean(); k++) { Thread.sleep(20); ShadowLooper.idleMainLooper(); }
        ShadowLooper.idleMainLooper();
        assertTrue("condition reached", c.getAsBoolean());
    }
    @org.junit.After public void resetHooks() {
        Updater.fetch = Updater::readText; Updater.downloader = Updater::download; Updater.verifier = Updater::verifyApk;
        Updater.installer = Updater::install; Updater.canInstall = Updater::mayInstall; pageDlg = null;
    }

    @Test public void updPrompt() throws Exception {
        new java.io.File("/tmp/shots").mkdirs();
        MainActivity a = start();
        a.showUpdatePrompt("7.99.0", "New: the app checks for updates when it opens.");
        assertNotNull(findText(top(), Button.class, a.getString(R.string.upd_auto_now)));
        assertNotNull(findText(top(), Button.class, a.getString(R.string.upd_auto_later)));
        snapDialog("upd_prompt", true);
    }

    /** Drives the real update page with the real buttons; only the network, file verification and Android installer are replaced. */
    @Test public void updFlow() throws Exception {
        new java.io.File("/tmp/shots").mkdirs();
        MainActivity a = start();
        a.prefs.edit().remove("upd_url").apply();
        assertEquals(MainActivity.DEFAULT_UPD_URL, a.updUrl());
        a.prefs.edit().putString("upd_url", "https://example.com/update.json").apply();
        assertEquals("https://example.com/update.json", a.updUrl());
        a.showSettings();
        snapDialog("upd_settings", true);
        assertNotNull("update row in settings", findText(top(), TextView.class, a.getString(R.string.upd_row)));
        a.showUpdate();
        pageDlg = ShadowDialog.getLatestDialog();
        String installedName = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
        assertEquals("page shows the installed version", BuildConfig.VERSION_NAME, installedName);
        assertNotNull(findText(top(), TextView.class, a.getString(R.string.upd_current_fmt, installedName)));
        Button check = (Button) findText(top(), Button.class, a.getString(R.string.upd_check));
        Button dl = (Button) findText(top(), Button.class, a.getString(R.string.upd_download));
        Button src = (Button) findText(top(), Button.class, a.getString(R.string.upd_set_source));
        assertEquals(View.GONE, dl.getVisibility());
        int cur = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionCode;
        assertEquals(BuildConfig.VERSION_CODE, cur);
        snapDialog("upd_start");

        // up to date: no download button
        Updater.fetch = u -> manifest(cur);
        check.performClick(); waitFor(() -> a.getString(R.string.upd_latest).equals(statusText(a)));
        assertEquals(View.GONE, dl.getVisibility());
        // unreachable or invalid manifest
        Updater.fetch = u -> { throw new java.io.IOException("down"); };
        check.performClick(); waitFor(() -> a.getString(R.string.upd_failed_net).equals(statusText(a)));
        assertEquals(View.GONE, dl.getVisibility()); assertTrue(check.isEnabled());
        Updater.fetch = u -> "{\"versionCode\":99}";
        check.performClick(); waitFor(() -> a.getString(R.string.upd_failed_net).equals(statusText(a)));

        // newer version found: compared with the installed 48
        Updater.fetch = u -> manifest(cur + 1);
        check.performClick(); waitFor(() -> dl.getVisibility() == View.VISIBLE);
        assertTrue(statusText(a).contains("7.99.0") && statusText(a).contains("test notes"));
        snapDialog("upd_available");

        // permission gate: no download until Android allows installs from this app
        Updater.canInstall = c -> false;
        final int[] calls = {0};
        Updater.downloader = (i, f, p) -> { calls[0]++; return true; };
        dl.performClick(); ShadowLooper.idleMainLooper();
        assertEquals(a.getString(R.string.upd_need_permission), statusText(a)); assertEquals(0, calls[0]);
        snapDialog("upd_permission");
        Updater.canInstall = c -> true;

        // download in progress: every button is off, a second tap does nothing
        final java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
        Updater.downloader = (i, f, p) -> { calls[0]++; p.on(63, 100); go.await(); return false; };   // ends as a fingerprint mismatch
        dl.performClick(); ShadowLooper.idleMainLooper();
        assertFalse(dl.isEnabled()); assertFalse(check.isEnabled()); assertFalse(src.isEnabled());
        dl.performClick(); check.performClick(); ShadowLooper.idleMainLooper();
        waitFor(() -> statusText(a).contains("%"));
        snapDialog("upd_downloading");
        go.countDown();
        waitFor(() -> a.getString(R.string.upd_failed_hash).equals(statusText(a)));
        assertEquals("a second tap during the download started nothing", 1, calls[0]);
        assertTrue("retry possible after failure", dl.isEnabled() && check.isEnabled() && src.isEnabled() && dl.getVisibility() == View.VISIBLE);
        snapDialog("upd_error_hash");

        // verification failure (wrong key) is refused and the installer is never called
        final boolean[] installed = {false};
        Updater.downloader = (i, f, p) -> { java.nio.file.Files.write(f.toPath(), new byte[]{1}); return true; };
        Updater.verifier = (c, f, i) -> "signature";
        Updater.installer = (c, f) -> installed[0] = true;
        dl.performClick(); waitFor(() -> a.getString(R.string.upd_failed_verify).equals(statusText(a)));
        assertFalse(installed[0]); assertTrue(dl.isEnabled());
        assertFalse("refused file removed", new java.io.File(a.getCacheDir(), "upd/app.apk").exists());
        snapDialog("upd_error_verify");

        // network failure while downloading, then a good retry reaches the installer
        Updater.downloader = (i, f, p) -> { throw new java.io.IOException("reset"); };
        dl.performClick(); waitFor(() -> a.getString(R.string.upd_failed_net).equals(statusText(a)));
        assertFalse(installed[0]); assertTrue(dl.isEnabled());
        Updater.downloader = (i, f, p) -> { java.nio.file.Files.write(f.toPath(), new byte[]{1}); return true; };
        Updater.verifier = (c, f, i) -> null;
        dl.performClick(); waitFor(() -> installed[0]);
        waitFor(() -> a.getString(R.string.upd_confirm_note).equals(statusText(a)));
        assertTrue(dl.isEnabled());
        snapDialog("upd_handoff");
    }

    @Test public void dismissedPageCannotInstall() throws Exception { cancelledPageCannotInstall(false); }
    @Test public void destroyedActivityCannotInstall() throws Exception { cancelledPageCannotInstall(true); }
    void cancelledPageCannotInstall(boolean destroy) throws Exception {
        org.robolectric.android.controller.ActivityController<MainActivity> controller = org.robolectric.Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = controller.get();
        a.showUpdate();
        pageDlg = ShadowDialog.getLatestDialog();
        Updater.fetch = u -> manifest(999);
        Button check = (Button) findText(top(), Button.class, a.getString(R.string.upd_check));
        Button dl = (Button) findText(top(), Button.class, a.getString(R.string.upd_download));
        check.performClick(); waitFor(() -> dl.getVisibility() == View.VISIBLE);
        Updater.canInstall = c -> true;
        java.util.concurrent.CountDownLatch began = new java.util.concurrent.CountDownLatch(1), finish = new java.util.concurrent.CountDownLatch(1), ended = new java.util.concurrent.CountDownLatch(1);
        final java.io.File[] file = {null};
        final boolean[] installed = {false};
        Updater.downloader = (i, f, p) -> { file[0] = f; began.countDown(); finish.await(); java.nio.file.Files.write(f.toPath(), new byte[]{1}); ended.countDown(); return true; };
        Updater.verifier = (c, f, i) -> null;
        Updater.installer = (c, f) -> installed[0] = true;
        dl.performClick(); assertTrue(began.await(3, java.util.concurrent.TimeUnit.SECONDS));
        if (destroy) controller.pause().stop().destroy();
        else pageDlg.dismiss();
        finish.countDown(); assertTrue(ended.await(3, java.util.concurrent.TimeUnit.SECONDS));
        waitFor(() -> !file[0].exists());
        assertFalse("no installer after page dismissal", installed[0]);
        if (!destroy) {
            a.showUpdate();
            pageDlg = ShadowDialog.getLatestDialog();
            assertEquals(View.GONE, findText(top(), Button.class, a.getString(R.string.upd_download)).getVisibility());
        }
    }

    String statusText(MainActivity a) {
        android.view.ViewGroup g = (android.view.ViewGroup) top();
        java.util.ArrayList<TextView> all = new java.util.ArrayList<>(); collect(g, all);
        String note = a.getString(R.string.upd_confirm_note);
        int notes = 0; for (TextView t : all) if (t.getText().toString().equals(note)) notes++;
        // an exact status line always wins: the page keeps showing the found version ("7.99.0") while it installs
        java.util.List<String> exact = java.util.Arrays.asList(a.getString(R.string.upd_checking), a.getString(R.string.upd_latest),
                a.getString(R.string.upd_failed_net), a.getString(R.string.upd_failed_hash), a.getString(R.string.upd_failed_verify),
                a.getString(R.string.upd_need_permission), a.getString(R.string.upd_no_source));
        String hit = null;
        for (TextView t : all) { String x = t.getText().toString(); if (exact.contains(x)) hit = x; }
        if (hit != null) return hit;
        if (notes >= 2) return note;   // handoff: the status line shows it and the footer carries the same text
        for (TextView t : all) { String x = t.getText().toString();
            if (x.startsWith(a.getString(R.string.upd_checking)) || x.contains("7.99.0") || x.contains("%")) hit = x; }
        return hit == null ? "" : hit;
    }
    static void collect(View v, java.util.List<TextView> out) {
        if (v instanceof TextView) out.add((TextView) v);
        if (v instanceof android.view.ViewGroup) for (int k = 0; k < ((android.view.ViewGroup) v).getChildCount(); k++) collect(((android.view.ViewGroup) v).getChildAt(k), out);
    }
}
