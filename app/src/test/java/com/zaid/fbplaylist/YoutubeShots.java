package com.zaid.fbplaylist;

import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import static org.junit.Assert.*;
import org.junit.Test;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

/** UI evidence for YouTube links. A drawn stand-in picture replaces the video (Robolectric cannot run a real WebView). */
@Config(sdk = 34, qualifiers = "ar-w360dp-h740dp-xhdpi", application = android.app.Application.class)
public class YoutubeShots extends ScreenShots {
    static { YtNative.enabled = false; }
    static final String YT = "https://youtu.be/dQw4w9WgXcQ?si=abc";

    /** The player rectangle must not intersect our top bar or our controls. */
    void assertNoOverlap(MainActivity a, boolean fs) {
        android.widget.FrameLayout.LayoutParams vp = (android.widget.FrameLayout.LayoutParams) a.videoBox.getLayoutParams();
        int H = a.rootView.getHeight();
        a.lowerPage.measure(View.MeasureSpec.makeMeasureSpec(a.rootView.getWidth(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.AT_MOST));
        int botH = a.lowerPage.getMeasuredHeight();
        assertTrue("player ends above the controls: " + (vp.topMargin + vp.height) + " <= " + (H - botH), vp.topMargin + vp.height <= H - botH + 1);
        if (!fs && a.rootView.getWidth() < a.rootView.getHeight()) assertTrue("player starts below the top bar: " + vp.topMargin + " >= " + a.topBar.getHeight(), vp.topMargin >= a.topBar.getHeight());
        assertTrue("YouTube minimum 200x200", vp.height >= a.dp(200) - 1 && vp.width >= a.dp(200));
    }

    @Test public void ytBotWallOpensYoutubeInOneTap() throws Exception {
        new java.io.File("/tmp/shots").mkdirs();
        MainActivity a = start();
        a.bridgeOk = true;
        a.findViewById(R.id.home_fab_add).performClick();
        android.widget.EditText et = (android.widget.EditText) findText(ShadowDialog.getLatestDialog().getWindow().getDecorView(), android.widget.EditText.class, null);
        et.setText(YT);
        Button b = (Button) findText(ShadowDialog.getLatestDialog().getWindow().getDecorView(), Button.class, a.getString(R.string.add_btn_single));
        b.performClick(); ShadowLooper.idleMainLooper();
        a.showError(a.getString(R.string.err_yt_bot) + "\n[bot wall, direct, np VR:LOGIN_REQUIRED IOS:LOGIN_REQUIRED AND:LOGIN_REQUIRED NP:SignInConfirmNotBotException]", MainActivity.ERR_BOT);
        Button open = a.findViewById(R.id.btn_open_fb), retry = a.findViewById(R.id.btn_retry);
        assertEquals(View.VISIBLE, open.getVisibility());
        assertEquals(View.VISIBLE, retry.getVisibility());
        assertEquals(a.getString(R.string.open_yt), open.getText().toString());
        assertEquals("Open in YouTube is the primary button", 0xFF0B0D10, open.getCurrentTextColor());
        assertNotEquals("Retry is the small text button", 0xFF0B0D10, retry.getCurrentTextColor());
        snapAct(a, "yt_botwall");
    }

    @Test public void ytHome() throws Exception {
        new java.io.File("/tmp/shots").mkdirs();
        MainActivity a = start();
        snapAct(a, "yt_home");
    }

    @Test public void ytAddAndPlayer() throws Exception {
        new java.io.File("/tmp/shots").mkdirs();
        MainActivity a = start();
        a.bridgeOk = true;   // Robolectric has no real WebView bridge
        a.findViewById(R.id.home_fab_add).performClick();
        android.widget.EditText et = (android.widget.EditText) findText(ShadowDialog.getLatestDialog().getWindow().getDecorView(), android.widget.EditText.class, null);
        et.setText(YT); snapDialog("yt_add_one");
        Button b = (Button) findText(ShadowDialog.getLatestDialog().getWindow().getDecorView(), Button.class, a.getString(R.string.add_btn_single));
        assertNotNull(b); assertTrue(b.isEnabled());
        b.performClick(); ShadowLooper.idleMainLooper();
        assertTrue(a.store.single);
        assertTrue("goes to the YouTube path", a.ytMode);
        assertEquals("no loading panel over YouTube", View.GONE, a.loadingView.getVisibility());
        assertNotNull(a.shared.find(YT));
        // pretend the embedded player reported it started (event path used by yt.html)
        a.onPlayerEvent("{\"t\":\"" + a.token + "\",\"e\":\"started\"}");
        a.onPlayerEvent("{\"t\":\"" + a.token + "\",\"e\":\"progress\",\"pos\":83,\"dur\":212}");
        assertTrue(a.started); assertTrue(a.playing);
        assertTrue("+-10 on", a.findViewById(R.id.btn_back10).isEnabled() && a.findViewById(R.id.btn_fwd10).isEnabled());
        assertFalse("seek bar stays off", a.findViewById(R.id.seek).isEnabled());
        a.findViewById(R.id.seek_row).setVisibility(View.VISIBLE);
        a.showControls();
        a.findViewById(R.id.web).setVisibility(View.GONE);
        snapAct(a, "yt_pre"); a.applyLayout(); snapAct(a, "yt_pre2");
        assertEquals("no tap layer in front of the YouTube player", View.GONE, a.overlay.getVisibility());
        assertNoOverlap(a, false);
        a.controlsShown = false; a.applyLayout(); snapAct(a, "yt_pre3");
        assertEquals("controls stay visible without taps", 1f, a.lowerPage.getAlpha(), 0.01f);
        assertNoOverlap(a, false);
        a.controlsShown = true; a.applyLayout(); snapAct(a, "yt_pre4");
        putFrame(a, 1280, 720);
        assertEquals("1:23", ((TextView) a.findViewById(R.id.seek_pos)).getText().toString());
        assertEquals("3:32", ((TextView) a.findViewById(R.id.seek_dur)).getText().toString());
        snapAct(a, "yt_player");
        a.fullscreen = true; a.applyLayout(); a.showControls();
        snapAct(a, "yt_player_fullscreen_pre"); a.applyLayout();
        assertNoOverlap(a, true);
        snapAct(a, "yt_player_fullscreen");
        // errors from YouTube
        a.fullscreen = false; a.applyLayout();
        a.onPlayerEvent("{\"t\":\"" + a.token + "\",\"e\":\"yterror\",\"code\":100}");
        assertEquals("player removed before our error panel appears", View.GONE, a.web.getVisibility());
        a.findViewById(R.id.video_bg).setVisibility(View.GONE);
        for (int k = ((android.view.ViewGroup)a.videoBox).getChildCount() - 1; k >= 0; k--) {
            View v = ((android.view.ViewGroup)a.videoBox).getChildAt(k);
            if (v instanceof android.widget.ImageView && v.getId() == View.NO_ID) ((android.view.ViewGroup)a.videoBox).removeViewAt(k);
        }
        assertEquals(View.VISIBLE, a.findViewById(R.id.btn_open_fb).getVisibility());
        assertEquals(a.getString(R.string.open_yt), ((Button) a.findViewById(R.id.btn_open_fb)).getText().toString());
        snapAct(a, "yt_error");
    }
}
