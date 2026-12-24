package com.zaid.fbplaylist;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.TimeUnit;

/**
 * Captures every rebuilt screen in all six colour schemes, for the side-by-side comparison against his mockups.
 * Renders the real activity (Robolectric, native graphics, Arabic, 360dp wide) — the same harness the project already uses.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "ar-w360dp-h740dp-xhdpi", application = android.app.Application.class)
public class RedesignShots {
    static final String OUT = "/tmp/redesign";

    static void snap(View v, String name) throws Exception {
        int w = RuntimeEnvironment.getApplication().getResources().getDisplayMetrics().widthPixels;
        int h = RuntimeEnvironment.getApplication().getResources().getDisplayMetrics().heightPixels;
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, v.getMeasuredWidth(), v.getMeasuredHeight());
        Bitmap bm = Bitmap.createBitmap(v.getMeasuredWidth(), v.getMeasuredHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm); c.drawColor(0xFF05080F); v.draw(c);
        new File(OUT).mkdirs();
        try (FileOutputStream o = new FileOutputStream(OUT + "/" + name + ".png")) { bm.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    static void snapDialog(String name) throws Exception {
        ShadowLooper.idleMainLooper();
        Dialog d = ShadowDialog.getLatestDialog();
        snap(d.getWindow().getDecorView(), name);
    }

    static void snapAct(MainActivity a, String name) throws Exception {
        ShadowLooper.idleMainLooper();
        snap(a.getWindow().getDecorView(), name);
    }

    static void dismissAll() { for (Dialog d : ShadowDialog.getShownDialogs()) d.dismiss(); ShadowLooper.idleMainLooper(); }

    MainActivity start(String scheme) {
        RuntimeEnvironment.getApplication().getSharedPreferences("pl", Context.MODE_PRIVATE)
                .edit().putString("scheme", scheme).apply();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        ShadowLooper.idleMainLooper(4000, TimeUnit.MILLISECONDS);
        return a;
    }

    /** A second and third list with real-looking parts, so the lists pages have something to show. */
    static void seed(MainActivity a) {
        PlaylistStore.ListInfo anime = a.store.createList("أقلام ومسلسلات");
        PlaylistStore.ListInfo misc = a.store.createList("مقاطع متنوعة");
        if (anime != null) {
            a.store.switchTo(anime.id);
            a.store.addAll(java.util.Arrays.asList(
                    "https://www.facebook.com/watch/?v=2001", "https://www.facebook.com/watch/?v=2002",
                    "https://www.facebook.com/watch/?v=2003", "https://www.facebook.com/watch/?v=2004",
                    "https://www.facebook.com/watch/?v=2005"), "الجزء %d");
            a.store.setResume(2, 380); a.store.setDuration(2, 620);
        }
        if (misc != null) {
            a.store.switchTo(misc.id);
            a.store.addAll(java.util.Arrays.asList("https://www.facebook.com/watch/?v=3001", "https://www.facebook.com/watch/?v=3002"), "مقطع %d");
        }
        a.store.switchTo(a.store.lists.get(0).id);
        a.refreshHomeText();
    }

    void allScreens(String scheme) throws Exception {
        MainActivity a = start(scheme);
        seed(a);
        a.idx = 2; a.store.setResume(2, 380); a.store.setDuration(2, 620);
        a.refreshHomeText();
        snapAct(a, scheme + "_01_home");

        a.showLists(); snapDialog(scheme + "_02_lists"); dismissAll();

        a.showManageLinks(a.store.lists.get(1)); snapDialog(scheme + "_03_list_detail"); dismissAll();

        a.showSettings(); snapDialog(scheme + "_04_settings"); dismissAll();

        a.showSchemes(); snapDialog(scheme + "_05_schemes"); dismissAll();

        // update page in its success state, as he drew it: a stubbed check that finds a newer version (capture only)
        Updater.Fetch savedFetch = Updater.fetch;
        Updater.fetch = (Updater.Fetch) u -> "{\"versionCode\":999,\"versionName\":\"7.99.0\",\"apkUrl\":\"https://example.com/a.apk\",\"sha256\":\"" + "ab".repeat(32) + "\",\"notes\":\"\"}";
        a.showUpdate();
        Button updCheck = (Button) ScreenShots.findText(ShadowDialog.getLatestDialog().getWindow().getDecorView(), Button.class, a.getString(R.string.upd_check));
        if (updCheck != null) { updCheck.performClick(); for (int k = 0; k < 120; k++) { Thread.sleep(20); ShadowLooper.idleMainLooper(); } }
        snapDialog(scheme + "_06_update");
        dismissAll();
        Updater.fetch = savedFetch;

        a.showAddSmart(); snapDialog(scheme + "_07_add_video"); dismissAll();

        // player: real chrome over a placeholder frame (Robolectric cannot decode video)
        a.findViewById(R.id.empty_panel).setVisibility(View.GONE);
        a.findViewById(R.id.home_fab_add).setVisibility(View.GONE);
        a.idx = 2; a.updateInfo();   // a part inside a list, so previous/next and the list button show
        a.findViewById(R.id.seek_row).setVisibility(View.VISIBLE);
        ((android.widget.SeekBar) a.findViewById(R.id.seek)).setProgress(120);
        ((TextView) a.findViewById(R.id.seek_pos)).setText("01:23");
        ((TextView) a.findViewById(R.id.seek_dur)).setText("05:40");
        a.started = true; a.playing = true; a.updatePlayIcon();
        a.showControls();
        a.applyLayout();
        snapAct(a, scheme + "_08_player");

        // next-up card
        a.nextPending = true; a.nextLeft = 5; a.showNextText();
        a.findViewById(R.id.next_card).setVisibility(View.VISIBLE);
        a.findViewById(R.id.next_card).bringToFront();
        snapAct(a, scheme + "_09_next_up");
        a.nextPending = false;

        // no connection: the failure happens before anything starts, so the page stands alone
        a.started = false; a.playing = false; a.updatePlayIcon();
        a.showError(a.getString(R.string.err_native_net), MainActivity.ERR_NET);
        a.applyLayout();
        snapAct(a, scheme + "_10_no_connection");

        // splash on its own activity
        MainActivity s = start(scheme);
        s.findViewById(R.id.splash).setAlpha(1f);
        s.findViewById(R.id.splash).setVisibility(View.VISIBLE);   // captured before the 1.2 s fade
        snap(s.getWindow().getDecorView(), scheme + "_11_splash");

        // empty state
        MainActivity e = start(scheme);
        e.store.items.clear();
        e.refreshHomeText();
        snapAct(e, scheme + "_12_empty");
    }

    @Test public void blue() throws Exception { allScreens("blue"); }
    @Test public void purple() throws Exception { allScreens("purple"); }
    @Test public void green() throws Exception { allScreens("green"); }
    @Test public void red() throws Exception { allScreens("red"); }
    @Test public void pink() throws Exception { allScreens("pink"); }
    @Test public void gold() throws Exception { allScreens("gold"); }
}
