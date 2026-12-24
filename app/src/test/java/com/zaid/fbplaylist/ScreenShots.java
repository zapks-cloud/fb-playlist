package com.zaid.fbplaylist;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.TextView;
import android.widget.Button;
import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import java.io.FileOutputStream;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "ar-w360dp-h740dp-xhdpi", application = android.app.Application.class)
public class ScreenShots {
    static void snap(View v, String name) throws Exception { snap(v, name, false, true); }
    static void snap(View v, String name, boolean tall) throws Exception { snap(v, name, tall, false); }
    static void snap(View v, String name, boolean tall, boolean exact) throws Exception {
        int w = RuntimeEnvironment.getApplication().getResources().getDisplayMetrics().widthPixels;
        int h = RuntimeEnvironment.getApplication().getResources().getDisplayMetrics().heightPixels;
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(tall ? 3000 : h, exact ? View.MeasureSpec.EXACTLY : View.MeasureSpec.AT_MOST));
        v.layout(0, 0, v.getMeasuredWidth(), v.getMeasuredHeight());
        Bitmap bm = Bitmap.createBitmap(v.getMeasuredWidth(), v.getMeasuredHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm); c.drawColor(0xFF0B0D10); v.draw(c);
        new java.io.File("/tmp/shots").mkdirs();   // the folder is not guaranteed on a fresh machine or CI runner
        try (FileOutputStream o = new FileOutputStream("/tmp/shots/" + name + ".png")) { bm.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
    String pre = "w360_";
    void snapDialog(String name) throws Exception { snapDialog(name, false); }
    void snapDialog(String name, boolean tall) throws Exception {
        ShadowLooper.idleMainLooper();
        Dialog d = ShadowDialog.getLatestDialog();
        snap(d.getWindow().getDecorView(), pre + name, tall);
    }
    void snapAct(MainActivity a, String name) throws Exception { ShadowLooper.idleMainLooper(); snap(a.getWindow().getDecorView(), pre + name); }
    static void dismissAll() { for (Dialog d : ShadowDialog.getShownDialogs()) d.dismiss(); }
    MainActivity start() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        ShadowLooper.idleMainLooper(4000, java.util.concurrent.TimeUnit.MILLISECONDS);
        return a;
    }
    static void toPlayer(MainActivity a) {
        a.findViewById(R.id.empty_panel).setVisibility(View.GONE);
        a.findViewById(R.id.splash).setVisibility(View.GONE);
        a.findViewById(R.id.home_fab_add).setVisibility(View.GONE);
    }

    /** Standalone (shared) video in full screen, as on the user's phone: portrait 9:16 stand-in picture inside the 16:9 region. Labelled QA frame. */
    @Test public void fullscreenStandalone() throws Exception {
        new java.io.File("/tmp/shots").mkdirs();
        MainActivity a = start(); toPlayer(a);
        a.findViewById(R.id.web).setVisibility(View.GONE);
        a.store.enterSingle("https://www.facebook.com/watch/?v=1", a.getString(R.string.single_title)); a.applySingleUi(); a.updateInfo();
        a.showControls();
        a.findViewById(R.id.seek_row).setVisibility(View.VISIBLE);
        ((android.widget.SeekBar) a.findViewById(R.id.seek)).setProgress(10);
        ((TextView) a.findViewById(R.id.seek_pos)).setText("0:19"); ((TextView) a.findViewById(R.id.seek_dur)).setText("1:29:56");
        a.started = false; a.playing = false; a.updatePlayIcon();
        a.fullscreen = true; a.applyLayout(); a.showControls();
        a.started = true; a.currentError = null; a.updateSeekEnabled();
        putFrame(a, 720, 1280);
        snapAct(a, "fs_standalone");
        if (a.getResources().getDisplayMetrics().widthPixels > a.getResources().getDisplayMetrics().heightPixels) {   // landscape: one compact strip at the bottom, play centred, no second chip row
            int H = a.getResources().getDisplayMetrics().heightPixels, W = a.getResources().getDisplayMetrics().widthPixels;
            int[] lp = new int[2], ls = new int[2]; a.findViewById(R.id.btn_play).getLocationInWindow(lp); a.findViewById(R.id.seek).getLocationInWindow(ls);
            org.junit.Assert.assertTrue("seek in the bottom 30%", ls[1] > H * 0.7f);
            org.junit.Assert.assertTrue("main row in the bottom 22%", lp[1] > H * 0.78f);
            org.junit.Assert.assertEquals(View.GONE, a.findViewById(R.id.row2).getVisibility());
            org.junit.Assert.assertEquals("play centred", W / 2f, lp[0] + a.findViewById(R.id.btn_play).getWidth() / 2f, W * 0.02f);
            org.junit.Assert.assertTrue(a.findViewById(R.id.btn_full).isShown());
        }
        a.fullscreen = false; a.applyLayout(); snapAct(a, "standalone_nofs");
    }
    @Test public void homeAfterFullscreen() throws Exception {
        new java.io.File("/tmp/shots").mkdirs();
        MainActivity a = start(); toPlayer(a); a.started = true; a.showControls();
        a.toggleFullscreen(); snapAct(a, "fs_before_home");
        a.showHome(); snapAct(a, "home_after_fullscreen");
        org.junit.Assert.assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, a.getRequestedOrientation());
    }
    @Test public void homeShared() throws Exception {
        new java.io.File("/tmp/shots").mkdirs();
        MainActivity a = start();
        a.shared.addAll(java.util.Arrays.asList("https://www.facebook.com/watch/?v=1001", "https://www.facebook.com/reel/1002", "https://fb.watch/abcd1234/"), a.getString(R.string.single_title));
        a.shared.setFailed("https://fb.watch/abcd1234/", true);
        a.shared.setPos("https://www.facebook.com/watch/?v=1001", 754); a.shared.setPos("https://www.facebook.com/reel/1002", 95);
        a.refreshHomeText(); snapAct(a, "home_shared");
        // scrolled to the bottom: the last row and the label must end above the + button
        View col = a.findViewById(R.id.home_col); android.widget.ScrollView sv = (android.widget.ScrollView) col.getParent();
        View root = a.getWindow().getDecorView();
        float d = a.getResources().getDisplayMetrics().density;
        root.measure(View.MeasureSpec.makeMeasureSpec(a.getResources().getDisplayMetrics().widthPixels, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(a.getResources().getDisplayMetrics().heightPixels, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, root.getMeasuredWidth(), root.getMeasuredHeight());
        sv.scrollTo(0, Math.max(0, col.getHeight() - sv.getHeight()));
        snap(root, pre + "home_shared_bottom");
        View lists = a.findViewById(R.id.home_lists), fab = a.findViewById(R.id.home_fab_add);
        int[] ll = new int[2], lf = new int[2]; lists.getLocationInWindow(ll); fab.getLocationInWindow(lf);
        org.junit.Assert.assertTrue("last row ends above the + button", ll[1] + lists.getHeight() <= lf[1]);
        org.junit.Assert.assertTrue("label visible above the + button", a.findViewById(R.id.home_lists_label).getBottom() - sv.getScrollY() < lf[1]);
    }
    @Test public void home() throws Exception {
        new java.io.File("/tmp/shots").mkdirs();
        MainActivity a = start();
        snapAct(a, "home_default");
        String id = a.store.curId;
        // stopped at part 7, 12:30 of 45:00
        a.idx = 6; a.store.setResume(6, 750); a.store.setDuration(6, 2700); a.refreshHomeText(); snapAct(a, "home_progress");
        a.store.setFinished(id, true); a.refreshHomeText(); snapAct(a, "home_finished");
        a.store.setFinished(id, false); a.idx = 0; a.store.setResume(0, 0); a.refreshHomeText(); snapAct(a, "home_fresh");
    }
    @Test public void errors() throws Exception {
        new java.io.File("/tmp/shots").mkdirs();
        MainActivity a = start(); toPlayer(a);
        int[] kinds = {MainActivity.ERR_NET, MainActivity.ERR_EMBED, MainActivity.ERR_LOGIN, MainActivity.ERR_INVALID, MainActivity.ERR_RESOLVE};
        String[] n = {"net", "embed", "login", "invalid", "resolve"};
        for (int i = 0; i < 5; i++) {
            String msg = i == 0 ? a.getString(R.string.err_load) : i == 1 ? a.getString(R.string.err_embed) : i == 2 ? a.getString(R.string.err_login) : i == 3 ? a.getString(R.string.err_invalid) : a.getString(R.string.err_resolve);
            a.showError(msg, kinds[i]); snapAct(a, "err_" + n[i]);
        }
    }
    @Test public void player() throws Exception {
        new java.io.File("/tmp/shots").mkdirs();
        MainActivity a = start(); toPlayer(a);
        a.findViewById(R.id.web).setVisibility(View.GONE);
        a.showControls();
        a.findViewById(R.id.btn_quality).setVisibility(View.VISIBLE);
        ((TextView) a.findViewById(R.id.quality_label)).setText("720p");
        snapAct(a, "player_controls");
        a.loadingView.setVisibility(View.VISIBLE); a.startLoadingUi(a.token); snapAct(a, "loading_0s");
        ShadowLooper.idleMainLooper(4500, java.util.concurrent.TimeUnit.MILLISECONDS); snapAct(a, "loading_4s");
        ShadowLooper.idleMainLooper(4000, java.util.concurrent.TimeUnit.MILLISECONDS); snapAct(a, "loading_8s");
    }
    @Test public void playerFull() throws Exception {
        new java.io.File("/tmp/shots").mkdirs();
        MainActivity a = start(); toPlayer(a);
        a.findViewById(R.id.web).setVisibility(View.GONE);
        a.showControls();
        a.findViewById(R.id.btn_quality).setVisibility(View.VISIBLE);
        ((TextView) a.findViewById(R.id.quality_label)).setText("720p");
        a.findViewById(R.id.seek_row).setVisibility(View.VISIBLE);
        for (int id : new int[]{R.id.btn_back10, R.id.btn_fwd10, R.id.seek}) { a.findViewById(id).setEnabled(true); a.findViewById(id).setAlpha(1f); }
        android.widget.SeekBar sb = a.findViewById(R.id.seek); sb.setProgress(430);
        ((TextView) a.findViewById(R.id.seek_pos)).setText("13:21"); ((TextView) a.findViewById(R.id.seek_dur)).setText("31:05");
        a.title.setText(a.getString(R.string.part_title_fmt, 3, "الجزء الثالث من القصة الطويلة جدا جدا جدا"));
        snapAct(a, "pf_controls");
        a.showSeekBubble(sb, "14:20");
        snapAct(a, "pf_drag");
        a.fullscreen = true; a.applyLayout();
        snapAct(a, "pf_fullscreen");
    }
    /** Local QA frame only (labelled): a drawn picture stands in for the video so the 16:9 area, the blurred sides and the overlays can be checked. Not Facebook content. */
    static Bitmap qaFrame(int w, int h) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b);
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setShader(new android.graphics.LinearGradient(0, 0, w, h, 0xFF1F7A8C, 0xFFE0A030, android.graphics.Shader.TileMode.CLAMP)); c.drawRect(0, 0, w, h, p);
        p.setShader(null); p.setColor(0xFFFFFFFF); p.setTextSize(h / 10f); p.setTextAlign(android.graphics.Paint.Align.CENTER);
        c.drawText("TEST FRAME", w / 2f, h * 0.5f, p); p.setTextSize(h / 18f); c.drawText("local UI QA only, not Facebook", w / 2f, h * 0.6f, p);
        p.setStyle(android.graphics.Paint.Style.STROKE); p.setStrokeWidth(6); p.setColor(0xFFFFFF00); c.drawRect(3, 3, w - 3, h - 3, p);
        return b;
    }
    void putFrame(MainActivity a, int fw, int fh) {
        android.widget.FrameLayout box = (android.widget.FrameLayout) a.videoBox;
        int bw = box.getWidth(), bh = box.getHeight();
        float sc = Math.min((float) bw / fw, (float) bh / fh);
        android.widget.ImageView iv = new android.widget.ImageView(a); iv.setScaleType(android.widget.ImageView.ScaleType.FIT_XY);
        iv.setImageBitmap(qaFrame(fw, fh));
        box.addView(iv, 2, new android.widget.FrameLayout.LayoutParams(Math.round(fw * sc), Math.round(fh * sc), android.view.Gravity.CENTER));
        a.letterboxed = Math.abs((float) bw / bh - (float) fw / fh) > 0.02f;
        a.setBlurBitmap(Bitmap.createScaledBitmap(qaFrame(fw, fh), 32, 18, true));
    }
    @Test public void qa() throws Exception {
        new java.io.File("/tmp/shots").mkdirs();
        MainActivity a = start(); toPlayer(a);
        a.findViewById(R.id.web).setVisibility(View.GONE);
        a.store.items.get(0).title = "حكاية الحوض الغائب";
        a.updateInfo(); a.showControls();
        a.findViewById(R.id.btn_quality).setVisibility(View.VISIBLE);
        ((TextView) a.findViewById(R.id.quality_label)).setText("720p");
        a.findViewById(R.id.seek_row).setVisibility(View.VISIBLE);
        ((android.widget.SeekBar) a.findViewById(R.id.seek)).setProgress(430);
        ((TextView) a.findViewById(R.id.seek_pos)).setText("13:21"); ((TextView) a.findViewById(R.id.seek_dur)).setText("31:05");
        snapAct(a, "qa_pre");
        putFrame(a, 1280, 720);
        a.started = true; a.currentError = null; a.updateSeekEnabled();
        for (int id : new int[]{R.id.btn_back10, R.id.btn_fwd10, R.id.seek}) { a.findViewById(id).setEnabled(true); a.findViewById(id).setAlpha(1f); }
        snapAct(a, "qa_play_169");
        a.playing = false; a.updatePlayIcon(); snapAct(a, "qa_paused");
        a.playing = true; a.updatePlayIcon();
        ((android.widget.FrameLayout) a.videoBox).removeViewAt(2); putFrame(a, 960, 720);
        snapAct(a, "qa_pillarbox_blur");
        a.started = false; a.updateSeekEnabled(); snapAct(a, "qa_loading_disabled");
        a.finishedPlayback(); snapAct(a, "qa_end_card");
        a.cancelNextCountdown(); a.showError(a.getString(R.string.err_load)); snapAct(a, "qa_error");
    }
    @Test public void sheets() throws Exception {
        new java.io.File("/tmp/shots").mkdirs();
        MainActivity a = start();
        a.showPlaylist(true); snapDialog("parts");
        dismissAll(); a.idx = 12; a.lastPos = 330; a.showPlaylist(true); snapDialog("parts_mid");
        dismissAll(); a.showSettings(); snapDialog("settings", true);
        dismissAll(); a.showLists(); snapDialog("lists");
    }

    static View byText(View root, String t) {
        View found = null;
        if (root instanceof TextView && t.contentEquals(((TextView) root).getText())) found = root;
        if (root instanceof android.view.ViewGroup) { android.view.ViewGroup g = (android.view.ViewGroup) root; for (int k = 0; k < g.getChildCount(); k++) { View r = byText(g.getChildAt(k), t); if (r != null) found = r; } }
        return found;
    }
    static void click(View v) { View p = v; while (p != null && !p.isClickable()) p = (View) (p.getParent() instanceof View ? p.getParent() : null); org.junit.Assert.assertNotNull(p); p.performClick(); ShadowLooper.idleMainLooper(); }

    @Test public void dangerAndQuality() throws Exception {
        new java.io.File("/tmp/shots").mkdirs();
        MainActivity a = start();
        a.store.createList("اختبار"); org.junit.Assert.assertEquals(2, a.store.lists.size());
        a.showSettings(); ShadowLooper.idleMainLooper();
        Dialog settings = ShadowDialog.getLatestDialog();
        click(byText(settings.getWindow().getDecorView(), a.getString(R.string.quality_default))); snapDialog("quality_default");
        ShadowDialog.getLatestDialog().dismiss();
        click(byText(settings.getWindow().getDecorView(), a.getString(R.string.reset_all_lists))); snapDialog("danger_confirm");
        // cancel keeps the lists
        Dialog confirm = ShadowDialog.getLatestDialog();
        click(byText(confirm.getWindow().getDecorView(), a.getString(R.string.cancel)));
        org.junit.Assert.assertEquals(2, a.store.lists.size());
        click(byText(settings.getWindow().getDecorView(), a.getString(R.string.reset_all_lists)));
        confirm = ShadowDialog.getLatestDialog();
        click(byText(confirm.getWindow().getDecorView(), a.getString(R.string.reset_all_lists)));
        org.junit.Assert.assertEquals(1, a.store.lists.size());
    }

    @Test public void removeAndUndo() throws Exception {
        MainActivity a = start();
        int n = a.store.items.size(); a.idx = 5;
        a.removePart(2, null); org.junit.Assert.assertEquals(n - 1, a.store.items.size()); org.junit.Assert.assertEquals(4, a.idx);
        a.removePart(10, null); org.junit.Assert.assertEquals(4, a.idx);
        a.removePart(4, null); org.junit.Assert.assertEquals(n - 3, a.store.items.size()); org.junit.Assert.assertEquals(4, a.idx);
    }

    static android.widget.EditText findEdit(View r) {
        if (r instanceof android.widget.EditText) return (android.widget.EditText) r;
        if (r instanceof android.view.ViewGroup) { android.view.ViewGroup g = (android.view.ViewGroup) r; for (int k = 0; k < g.getChildCount(); k++) { android.widget.EditText e = findEdit(g.getChildAt(k)); if (e != null) return e; } }
        return null;
    }
    @Test public void undoBar() throws Exception {
        new java.io.File("/tmp/shots").mkdirs();
        MainActivity a = start();
        int n = a.store.items.size();
        a.showPlaylist(true); ShadowLooper.idleMainLooper();
        Dialog d = ShadowDialog.getLatestDialog();
        a.removePart(2, null);
        android.widget.EditText e = findEdit(d.getWindow().getDecorView()); e.setText(" "); e.setText(""); ShadowLooper.idleMainLooper();
        snapDialog("parts_undo");
        org.junit.Assert.assertEquals(n - 1, a.store.items.size());
        click(byText(d.getWindow().getDecorView(), a.getString(R.string.undo)));
        org.junit.Assert.assertEquals(n, a.store.items.size());
    }

    @Test public void singleVideo() throws Exception {
        new java.io.File("/tmp/shots").mkdirs();
        android.content.Intent in = new android.content.Intent(android.content.Intent.ACTION_SEND); in.setType("text/plain");
        in.putExtra(android.content.Intent.EXTRA_TEXT, "https://www.facebook.com/watch/?v=111111111111");
        MainActivity a = Robolectric.buildActivity(MainActivity.class, in).setup().get();
        ShadowLooper.idleMainLooper(4000, java.util.concurrent.TimeUnit.MILLISECONDS);
        a.findViewById(R.id.web).setVisibility(View.GONE);
        snapAct(a, "single_loading");
        ShadowLooper.idleMainLooper(8, java.util.concurrent.TimeUnit.SECONDS); snapAct(a, "single_loading_8s");
        a.loadingView.setVisibility(View.GONE); a.showControls(); snapAct(a, "single_controls");
        a.showError(a.getString(R.string.err_embed), MainActivity.ERR_EMBED); snapAct(a, "single_err_embed");
        a.showError(a.getString(R.string.err_load), MainActivity.ERR_NET); snapAct(a, "single_err_net");
    }
    /** The launch splash must cover the whole screen, including the Home + button (which has its own elevation). */
    @Test public void splashCoversPlusButton() throws Exception {
        new java.io.File("/tmp/shots").mkdirs();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        View sp = a.findViewById(R.id.splash);
        assertTrue(a.findViewById(R.id.home_fab_add).getVisibility() == View.VISIBLE);
        sp.animate().cancel(); sp.setAlpha(1f); sp.setVisibility(View.VISIBLE);
        snapAct(a, "splash_over_fab");
        assertTrue("splash must be above the + button", sp.getElevation() > a.findViewById(R.id.home_fab_add).getElevation());
    }
    /** Portrait (9:16) video on a portrait phone: old 16:9 region with blurred sides vs the whole-window fit. Labelled QA frames, not Facebook content. */
    @Test public void tallVideoFillsWindow() throws Exception {
        new java.io.File("/tmp/shots").mkdirs();
        MainActivity a = start(); toPlayer(a);
        a.findViewById(R.id.web).setVisibility(View.GONE);
        a.store.items.get(0).title = "Part 19";
        a.updateInfo(); a.showControls();
        a.findViewById(R.id.seek_row).setVisibility(View.VISIBLE);
        a.started = true; a.currentError = null; a.updateSeekEnabled();
        snapAct(a, "tall_before_region");   // nativeMode false: the old 16:9 region
        putFrame(a, 720, 1280);
        snapAct(a, "tall_before");
        ((android.widget.FrameLayout) a.videoBox).removeViewAt(2);
        a.nativeMode = true; a.nVidW = 720; a.nVidH = 1280; a.applyLayout();
        ShadowLooper.idleMainLooper();
        putFrame(a, 720, 1280);
        snapAct(a, "tall_after");
    }
    static View findText(View v, Class<?> c, CharSequence txt) {
        if (c.isInstance(v) && (txt == null || (v instanceof TextView && txt.equals(((TextView) v).getText().toString())))) return v;
        if (v instanceof android.view.ViewGroup) for (int k = 0; k < ((android.view.ViewGroup) v).getChildCount(); k++) { View r = findText(((android.view.ViewGroup) v).getChildAt(k), c, txt); if (r != null) return r; }
        return null;
    }
    static final String L1 = "https://www.facebook.com/watch/?v=2001", L2 = "https://www.facebook.com/reel/2002", L3 = "https://fb.watch/abcd1234/";

    /** Home + : one link = single video that plays; several = a new list holding them, opened numbered. Real activity, QA frames. */
    @Test public void smartAdd() throws Exception {
        new java.io.File("/tmp/shots").mkdirs();
        MainActivity a = start();
        a.findViewById(R.id.home_fab_add).performClick();
        {
            android.widget.EditText et = (android.widget.EditText) findText(ShadowDialog.getLatestDialog().getWindow().getDecorView(), android.widget.EditText.class, null);
            et.setText(L1); snapDialog("add_one");
            Button b = (Button) findText(ShadowDialog.getLatestDialog().getWindow().getDecorView(), Button.class, a.getString(R.string.add_btn_single));
            assertNotNull(b); assertTrue(b.isEnabled());
            et.setText(L1 + "\n" + L2 + "\n" + L3); snapDialog("add_many");
            Button m = (Button) findText(ShadowDialog.getLatestDialog().getWindow().getDecorView(), Button.class, a.getString(R.string.add_btn_many));
            assertNotNull(m);
            int lists = a.store.lists.size();
            m.performClick(); ShadowLooper.idleMainLooper();
            assertEquals(lists + 1, a.store.lists.size());
            assertEquals(3, a.store.items.size());
            assertFalse(a.store.single);
            snapDialog("list_page_numbered");
            // rebuilt list rows: a number badge next to the title instead of "1. title" in one line
            assertNotNull(findText(ShadowDialog.getLatestDialog().getWindow().getDecorView(), TextView.class, a.store.items.get(0).title));
            View menu = findText(ShadowDialog.getLatestDialog().getWindow().getDecorView(), android.widget.ImageButton.class, null);
            assertNotNull(menu);
        }
        // one link: single video
        dismissAll();
        a.findViewById(R.id.home_fab_add).performClick();
        android.widget.EditText et = (android.widget.EditText) findText(ShadowDialog.getLatestDialog().getWindow().getDecorView(), android.widget.EditText.class, null);
        et.setText(L1);
        ((Button) findText(ShadowDialog.getLatestDialog().getWindow().getDecorView(), Button.class, a.getString(R.string.add_btn_single))).performClick();
        ShadowLooper.idleMainLooper();
        assertTrue(a.store.single);
        assertNotNull(a.shared.find(L1));
    }
    @Test public void listPageActions() throws Exception {
        new java.io.File("/tmp/shots").mkdirs();
        MainActivity a = start();
        PlaylistStore.ListInfo l = a.store.createList("مسلسل تجريبي");
        a.makeCurrent(l.id); a.store.addAll(java.util.Arrays.asList(L1, L2, L3), "Part %d");
        a.refreshHomeText(); snapAct(a, "home_with_lists");
        a.showManageLinks(l); ShadowLooper.idleMainLooper();
        View root = ShadowDialog.getLatestDialog().getWindow().getDecorView();
        // the list menu (rename, reset, delete) is on this page, in the top bar
        android.widget.ImageButton menu = (android.widget.ImageButton) findText(root, android.widget.ImageButton.class, null);
        assertNotNull(menu);
        View m2 = null; java.util.ArrayList<View> out = new java.util.ArrayList<>(); root.findViewsWithText(out, a.getString(R.string.list_actions), View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        for (View v : out) if (v instanceof android.widget.ImageButton) m2 = v;
        assertNotNull(m2);
        m2.performClick(); ShadowLooper.idleMainLooper();
        snapDialog("list_page_menu");
        View delRow = findText(ShadowDialog.getLatestDialog().getWindow().getDecorView(), TextView.class, a.getString(R.string.list_delete));
        assertNotNull(delRow);
        View c = delRow; while (c != null && !c.hasOnClickListeners()) c = (View) c.getParent();
        assertNotNull(c); c.performClick(); ShadowLooper.idleMainLooper();
        View confirm = findText(ShadowDialog.getLatestDialog().getWindow().getDecorView(), Button.class, a.getString(R.string.list_delete));
        assertNotNull(confirm);
        int n = a.store.lists.size();
        confirm.performClick(); ShadowLooper.idleMainLooper();
        assertEquals(n - 1, a.store.lists.size());   // the list is gone, nothing else
        snapAct(a, "home_after_delete");
    }
    /** Aspect-valid 9:16 marker frame: four coloured corner squares touching the frame corners and a centred circle. Local QA only, not Facebook. */
    static Bitmap markerFrame(int w, int h) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b);
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFF303840); c.drawRect(0, 0, w, h, p);
        int m = Math.round(w * 0.12f);
        p.setColor(0xFFFF0000); c.drawRect(0, 0, m, m, p);
        p.setColor(0xFF00FF00); c.drawRect(w - m, 0, w, m, p);
        p.setColor(0xFF0000FF); c.drawRect(0, h - m, m, h, p);
        p.setColor(0xFFFFFF00); c.drawRect(w - m, h - m, w, h, p);
        p.setColor(0xFFFFFFFF); c.drawCircle(w / 2f, h / 2f, w * 0.3f, p);
        return b;
    }
    static Bitmap snapBitmap(View v) {
        int w = RuntimeEnvironment.getApplication().getResources().getDisplayMetrics().widthPixels, h = RuntimeEnvironment.getApplication().getResources().getDisplayMetrics().heightPixels;
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, w, h);
        Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(bm); c.drawColor(0xFF0B0D10); v.draw(c);
        return bm;
    }
    static int near(int a, int b) { int d = 0; for (int s = 0; s <= 16; s += 8) d = Math.max(d, Math.abs(((a >> s) & 0xFF) - ((b >> s) & 0xFF))); return d; }

    /** Real fitSurface/applyLayout on the tall window; the marker frame sits exactly where the real surface is laid out. */
    /** The 7.9.8 diagnostic: the resolve error with its bracketed detail, built from the real shapeOf and StoryPost diag for the user's group link. */
    @Test public void resolveErrorWithDetail() throws Exception {
        MainActivity a = start(); toPlayer(a);
        String link = "https://www.facebook.com/groups/1354650306645459/permalink/1354658206644669/";
        StoryPost.Outcome o = StoryPost.find("<html><body>x</body></html>", "1354658206644669");
        a.cancelNextCountdown();
        a.showError(a.getString(R.string.err_resolve) + "\n[" + PlaylistStore.shapeOf(link) + " " + o.diag + "]", MainActivity.ERR_RESOLVE);
        snapAct(a, "qa_resolve_detail");
        System.out.println("RESOLVEDETAIL " + PlaylistStore.shapeOf(link) + " " + o.diag);
    }
    @Test public void tallVideoMarkersAllVisible() throws Exception {
        org.junit.Assume.assumeTrue("portrait-only check", !"land_".equals(pre));
        new java.io.File("/tmp/shots").mkdirs();
        MainActivity a = start(); toPlayer(a);
        a.findViewById(R.id.web).setVisibility(View.GONE);
        a.store.items.get(0).title = "Part 19"; a.updateInfo();
        a.surface.setVisibility(View.VISIBLE);
        a.nativeMode = true; a.started = true; a.currentError = null; a.nVidW = 720; a.nVidH = 1280;
        a.controlsShown = false; a.applyLayout(); ShadowLooper.idleMainLooper();
        View root = a.getWindow().getDecorView();
        snapBitmap(root);   // layout pass
        a.fitSurface(); ShadowLooper.idleMainLooper(); snapBitmap(root);
        a.fitSurface(); snapBitmap(root);
        int sw = a.surface.getWidth(), sh = a.surface.getHeight();
        int[] loc = new int[2]; a.surface.getLocationInWindow(loc);
        int W = root.getWidth(), H = root.getHeight();
        assertEquals("9:16 aspect kept", 720f / 1280f, (float) sw / sh, 0.01f);
        assertTrue("fits inside the window: " + loc[0] + "," + loc[1] + " " + sw + "x" + sh + " in " + W + "x" + H, loc[0] >= 0 && loc[1] >= 0 && loc[0] + sw <= W && loc[1] + sh <= H);
        assertEquals("whole width used", W, sw, 2);
        assertEquals(View.GONE, a.findViewById(R.id.video_bg).getVisibility());   // blur off
        // marker picture exactly in the surface rectangle
        android.widget.ImageView iv = new android.widget.ImageView(a); iv.setScaleType(android.widget.ImageView.ScaleType.FIT_XY);
        iv.setImageBitmap(markerFrame(720, 1280));
        a.surface.setVisibility(View.INVISIBLE);
        ((android.widget.FrameLayout) a.surface.getParent()).addView(iv, new android.widget.FrameLayout.LayoutParams(sw, sh, android.view.Gravity.CENTER));
        Bitmap bm = snapBitmap(root);
        try (FileOutputStream o = new FileOutputStream("/tmp/shots/tall_markers.png")) { bm.compress(Bitmap.CompressFormat.PNG, 100, o); }
        int in = 4;   // pixels inside each corner
        int[][] pts = {{loc[0] + in, loc[1] + in}, {loc[0] + sw - 1 - in, loc[1] + in}, {loc[0] + in, loc[1] + sh - 1 - in}, {loc[0] + sw - 1 - in, loc[1] + sh - 1 - in}};
        int[] want = {0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFF00};
        for (int k = 0; k < 4; k++) assertTrue("corner " + k + " got " + Integer.toHexString(bm.getPixel(pts[k][0], pts[k][1])), near(bm.getPixel(pts[k][0], pts[k][1]), want[k]) < 24);
        // the pixels just outside the frame (left/right if any, top/bottom) are the plain window background: no blur, no tint
        int cy = loc[1] + sh / 2, cx = loc[0] + sw / 2;
        int left = cx, right = cx, top = cy, bot = cy;
        while (left > 0 && near(bm.getPixel(left - 1, cy), 0xFFFFFFFF) < 40) left--;
        while (right < W - 1 && near(bm.getPixel(right + 1, cy), 0xFFFFFFFF) < 40) right++;
        while (top > 0 && near(bm.getPixel(cx, top - 1), 0xFFFFFFFF) < 40) top--;
        while (bot < H - 1 && near(bm.getPixel(cx, bot + 1), 0xFFFFFFFF) < 40) bot++;
        assertEquals("circle is round (width vs height)", right - left, bot - top, 3);
        assertTrue("circle size matches 60% of the frame width", Math.abs((right - left + 1) - sw * 0.6f) < 6);
        // plain black outside the frame (top and bottom bars)
        if (loc[1] > 6) assertTrue("top bar is plain", near(bm.getPixel(W / 2, loc[1] / 2), 0xFF000000) < 12 || near(bm.getPixel(W / 2, loc[1] / 2), 0xFF0B0D10) < 12);
        if (loc[1] + sh < H - 6) assertTrue("bottom bar is plain", near(bm.getPixel(W / 2, (loc[1] + sh + H) / 2), 0xFF000000) < 12 || near(bm.getPixel(W / 2, (loc[1] + sh + H) / 2), 0xFF0B0D10) < 12);
        System.out.println("TALLPROOF window=" + W + "x" + H + " frame=" + sw + "x" + sh + " at " + loc[0] + "," + loc[1] + " circle=" + (right - left + 1) + "x" + (bot - top + 1));
    }
}
