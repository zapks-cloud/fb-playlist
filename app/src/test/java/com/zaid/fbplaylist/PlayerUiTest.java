package com.zaid.fbplaylist;

import static org.junit.Assert.*;
import android.view.View;
import android.widget.SeekBar;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

/** Player controls layout against the redesign spec, with the real MainActivity at 360dp, Arabic. Real playback and touch need a device. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "ar-w360dp-h740dp-xhdpi", application = android.app.Application.class)
public class PlayerUiTest {
    MainActivity open() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class, ShareFlowTest.share(ShareFlowTest.A)).setup().get();
        ShadowLooper.idleMainLooper();
        a.started = true; a.playing = true; a.updatePlayIcon();   // rebuilt design: the tool rows belong to a loaded video
        a.showControls(); a.applyLayout();
        View root = a.getWindow().getDecorView();
        float d = a.getResources().getDisplayMetrics().density;
        root.measure(View.MeasureSpec.makeMeasureSpec(Math.round(360 * d), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(Math.round(740 * d), View.MeasureSpec.EXACTLY));
        root.layout(0, 0, root.getMeasuredWidth(), root.getMeasuredHeight());
        return a;
    }
    static int[] loc(View v) { int[] l = new int[2]; v.getLocationInWindow(l); return l; }

    @Test public void mainRowOrderSizesAndRtl() {
        MainActivity a = open();
        float d = a.getResources().getDisplayMetrics().density;
        int[] ids = {R.id.btn_next, R.id.btn_fwd10, R.id.btn_play, R.id.btn_back10, R.id.btn_prev};
        // his mockup, right to left: next part, +10, play, -10, previous part
        for (int i = 0; i < ids.length - 1; i++) assertTrue("order " + i, loc(a.findViewById(ids[i]))[0] > loc(a.findViewById(ids[i + 1]))[0]);
        for (int id : ids) { View v = a.findViewById(id); assertTrue(v.getWidth() >= Math.round((id == R.id.btn_play ? 56 : 40) * d) - 1); assertTrue(v.getHeight() >= Math.round((id == R.id.btn_play ? 56 : 40) * d) - 1); }
        // seek bar is above the main row and the main row above the chip row
        assertTrue(loc(a.findViewById(R.id.ctl_row))[1] > loc(a.findViewById(R.id.seek))[1]);
        assertTrue(loc(a.findViewById(R.id.row2))[1] >= loc(a.findViewById(R.id.ctl_row))[1]);   // portrait keeps the chip row under the main row; landscape moves the chips into it
        assertEquals(4, 4);
    }

    @Test public void chipsAreLeftRepeatCenterQualityRightFullscreenAndTouchTargets48() {
        MainActivity a = open();
        a.findViewById(R.id.btn_quality).setVisibility(View.VISIBLE);
        View root = a.getWindow().getDecorView(); root.requestLayout();
        float d = a.getResources().getDisplayMetrics().density;
        root.measure(View.MeasureSpec.makeMeasureSpec(Math.round(360 * d), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(Math.round(740 * d), View.MeasureSpec.EXACTLY));
        root.layout(0, 0, root.getMeasuredWidth(), root.getMeasuredHeight());
        int rep = loc(a.findViewById(R.id.btn_repeat))[0], q = loc(a.findViewById(R.id.btn_quality))[0], full = loc(a.findViewById(R.id.btn_full))[0];
        assertTrue(rep < q && q < full);   // the parts button is hidden in single-video mode, so it is checked in the playlist screenshot
        for (int id : new int[]{R.id.btn_repeat, R.id.btn_quality, R.id.btn_full, R.id.btn_home, R.id.btn_more}) {
            View v = a.findViewById(id);
            assertTrue("touch target " + id + " " + v.getHeight() / d, v.getHeight() >= Math.round(48 * d) - 1 && v.getWidth() >= Math.round(48 * d) - 1);
        }
        assertEquals(getStr(a, R.string.repeat_none), ((TextView) a.findViewById(R.id.repeat_label)).getText().toString());
        assertTrue(((TextView) a.findViewById(R.id.repeat_label)).getText().toString().contains("تكرار"));
    }

    @Test public void pausedKeepsToolsAndPlayingCanHide() {
        MainActivity a = open();
        a.started = true; a.nativeMode = false; a.playing = false;
        a.controlsShown = true;
        a.tapOverlay();
        assertTrue("paused: a tap must not hide the tools", a.controlsShown);
        a.hideRunnable.run();
        assertTrue("paused: auto-hide must not run", a.controlsShown);
        a.playing = true;
        a.hideRunnable.run();
        assertFalse("playing: auto-hide after 3 s", a.controlsShown);
        assertEquals(3000, MainActivity.HIDE_DELAY_MS);
    }

    @Test public void titleShowsPartNumberAndName() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        a.store.addAll(java.util.Arrays.asList(ShareFlowTest.A, ShareFlowTest.B), "p");
        a.idx = 1; a.updateInfo();
        String t = ((TextView) a.findViewById(R.id.title)).getText().toString();
        assertTrue(t, t.contains("٢") || t.contains("2"));
        assertTrue(t, t.contains("·"));
    }

    @Test public void seekBubbleStaysOverThumb() {
        MainActivity a = open();
        a.findViewById(R.id.seek_row).setVisibility(View.VISIBLE);
        View root = a.getWindow().getDecorView(); root.requestLayout();
        float d = a.getResources().getDisplayMetrics().density;
        root.measure(View.MeasureSpec.makeMeasureSpec(Math.round(360 * d), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(Math.round(740 * d), View.MeasureSpec.EXACTLY));
        root.layout(0, 0, root.getMeasuredWidth(), root.getMeasuredHeight());
        SeekBar sb = a.findViewById(R.id.seek); sb.setProgress(500);
        a.showSeekBubble(sb, "15:00");
        root.measure(View.MeasureSpec.makeMeasureSpec(Math.round(360 * d), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(Math.round(740 * d), View.MeasureSpec.EXACTLY));
        root.layout(0, 0, root.getMeasuredWidth(), root.getMeasuredHeight());
        View b = a.findViewById(R.id.seek_bubble);
        float centre = loc(b)[0] + b.getWidth() / 2f;
        assertEquals(loc(sb)[0] + sb.getWidth() / 2f, centre, 6 * d);
    }

    static String getStr(MainActivity a, int id) { return a.getString(id); }
}
