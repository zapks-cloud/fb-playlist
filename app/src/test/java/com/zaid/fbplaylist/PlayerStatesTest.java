package com.zaid.fbplaylist;

import static org.junit.Assert.*;
import android.view.View;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;
import java.util.concurrent.TimeUnit;

/** Player states against the redesign spec: 5 s next card, loading/error control states, 16:9 region, 48dp top bar, shared-link rows. Real playback needs a device. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "ar-w360dp-h740dp-xhdpi", application = android.app.Application.class)
public class PlayerStatesTest {
    MainActivity open() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        ShadowLooper.idleMainLooper(4000, TimeUnit.MILLISECONDS);
        ScreenShots.toPlayer(a);
        a.showControls();
        return a;
    }
    static void layout(MainActivity a) {
        View root = a.getWindow().getDecorView(); float d = a.getResources().getDisplayMetrics().density;
        root.measure(View.MeasureSpec.makeMeasureSpec(Math.round(360 * d), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(Math.round(740 * d), View.MeasureSpec.EXACTLY));
        root.layout(0, 0, root.getMeasuredWidth(), root.getMeasuredHeight());
    }

    @Test public void endCardCountsFiveSecondsThenAdvances() {
        MainActivity a = open(); a.idx = 0;
        a.finishedPlayback();
        assertTrue(a.nextPending);
        assertEquals(View.VISIBLE, a.findViewById(R.id.next_card).getVisibility());
        ShadowLooper.idleMainLooper(4, TimeUnit.SECONDS);
        assertTrue("still waiting at 4 s", a.nextPending);
        assertEquals(0, a.idx);
        ShadowLooper.idleMainLooper(1100, TimeUnit.MILLISECONDS);
        assertFalse(a.nextPending);
        assertEquals(1, a.idx);
    }
    @Test public void skipGoesAtOnceAndHomeCancels() {
        MainActivity a = open(); a.idx = 0;
        a.finishedPlayback();
        a.findViewById(R.id.next_skip).performClick();
        ShadowLooper.idleMainLooper();
        assertFalse(a.nextPending); assertEquals(1, a.idx);
        a.finishedPlayback(); assertTrue(a.nextPending);
        a.showHome(); assertFalse(a.nextPending);
        ShadowLooper.idleMainLooper(6, TimeUnit.SECONDS);
        assertEquals(1, a.idx);
    }
    @Test public void loadingDisablesEveryControlAndErrorKeepsNavigation() {
        MainActivity a = open();
        a.started = false; a.currentError = null; a.updateSeekEnabled();
        for (int id : new int[]{R.id.btn_play, R.id.btn_prev, R.id.btn_next, R.id.btn_back10, R.id.btn_fwd10, R.id.seek}) assertFalse("loading " + id, a.findViewById(id).isEnabled());
        a.showError("x");
        assertTrue(a.findViewById(R.id.btn_next).isEnabled());
        assertFalse(a.findViewById(R.id.btn_back10).isEnabled());
        // rebuilt design: with nothing started the error page fills the screen, so the tool rows are not on screen;
        // the way out is the error panel itself, and next/previous stay enabled for a video that was loading
        assertFalse("tools hidden behind the error page", a.findViewById(R.id.ctl_row).isShown() || a.findViewById(R.id.row2).isShown());
        assertTrue(a.findViewById(R.id.state_panel).isShown());
    }
    @Test public void videoRegionIs16by9AndTopBarIs48dpPlusInset() {
        MainActivity a = open(); a.applyLayout(); layout(a);
        View box = a.videoBox; float d = a.getResources().getDisplayMetrics().density;
        assertEquals(16f / 9f, (float) box.getWidth() / box.getHeight(), 0.03f);
        View tb = a.findViewById(R.id.top_bar);
        assertTrue(tb.getLayoutParams().height >= Math.round(48 * d));
        assertTrue(tb.getLayoutParams().height < Math.round(48 * d) + Math.round(60 * d));
    }
    @Test public void everySharedLinkIsPlayableFromHome() {
        MainActivity a = open();
        java.util.List<String> links = java.util.Arrays.asList("https://www.facebook.com/watch/?v=111", "https://www.facebook.com/watch/?v=222", "https://www.facebook.com/watch/?v=333");
        a.shared.addAll(links, "t"); a.refreshSharedCard();
        android.view.ViewGroup list = a.findViewById(R.id.shared_list);
        assertEquals(View.VISIBLE, list.getVisibility()); assertEquals(2, list.getChildCount());
        int before = a.store.items.size();
        ((android.view.ViewGroup) list.getChildAt(1)).getChildAt(0).performClick();
        assertEquals("https://www.facebook.com/watch/?v=333", a.sharedUrl);
        assertEquals(1, a.store.items.size());
        a.leaveSingle();
        assertEquals(before, a.store.items.size());
    }

    @Test public void homeFromFullscreenReturnsToPortraitAndKeepsState() {
        MainActivity a = open();
        a.idx = 3; a.store.setResume(3, 120);
        a.toggleFullscreen();
        assertTrue(a.fullscreen);
        assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, a.getRequestedOrientation());
        a.started = true; a.showControls();
        a.onBackPressed();   // back from the player: Home
        assertFalse(a.fullscreen);
        assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, a.getRequestedOrientation());
        ShadowLooper.idleMainLooper(5, TimeUnit.SECONDS);   // still portrait long after: Home never rotates back to landscape by itself
        assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, a.getRequestedOrientation());
        a.go(0, 0);   // opening a video frees the rotation again
        assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, a.getRequestedOrientation());
        assertEquals(19, a.store.items.size());   // the list is untouched
        assertFalse(a.store.single);
        assertEquals(View.VISIBLE, a.findViewById(R.id.btn_full).getVisibility());
    }
    @Test public void exitFullscreenButtonAlsoReturnsToPortrait() {
        MainActivity a = open();
        a.toggleFullscreen(); a.toggleFullscreen();
        assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, a.getRequestedOrientation());
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS);
        assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, a.getRequestedOrientation());
    }
    @Test public void homeButtonFromFullscreenAlsoResets() {
        MainActivity a = open(); a.toggleFullscreen();
        a.findViewById(R.id.btn_home).performClick();
        assertFalse(a.fullscreen);
        assertEquals(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, a.getRequestedOrientation());
    }

    static final String A1 = "https://www.facebook.com/watch/?v=111", A2 = "https://www.facebook.com/watch/?v=222";
    @Test public void sharedVideoKeepsItsProgressAndResumesFromIt() {
        MainActivity a = open();
        a.shared.addAll(java.util.Arrays.asList(A1), "t");
        a.playStandalone(A1);
        a.lastPos = 123; a.saveProgress();
        assertEquals(123, a.shared.find(A1).pos, 0.01);
        a.showHome();
        a.playStandalone(A1);
        assertEquals(123, a.lastPos, 0.01);   // resumes where it stopped
        a.lastPos = 0; a.saveProgress();     // finished: starts over next time
        assertEquals(0, a.shared.find(A1).pos, 0.01);
        // a second shared video keeps its own position
        a.shared.addAll(java.util.Arrays.asList(A2), "t"); a.playStandalone(A2); a.lastPos = 40; a.saveProgress();
        assertEquals(0, a.shared.find(A1).pos, 0.01); assertEquals(40, a.shared.find(A2).pos, 0.01);
        // persisted in its own store
        assertEquals(40, new SharedVideos(a.prefs).find(A2).pos, 0.01);
    }
    @Test public void deleteRemovesOnlyThatSharedVideoAfterConfirm() {
        MainActivity a = open();
        a.shared.addAll(java.util.Arrays.asList(A1, A2), "t"); a.refreshSharedCard();
        int lists = a.store.items.size();
        a.findViewById(R.id.shared_delete).performClick();           // card = the first link
        org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().getButton(android.content.DialogInterface.BUTTON_NEGATIVE).performClick();
        assertEquals(2, a.shared.size());                           // cancel keeps it
        a.findViewById(R.id.shared_delete).performClick();
        org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); ShadowLooper.idleMainLooper();
        assertEquals(1, a.shared.size()); assertNull("A1 gone", a.shared.find(A1)); assertNotNull("A2 kept", a.shared.find(A2));
        assertEquals(lists, a.store.items.size());                  // playlists untouched
        assertEquals(View.GONE, a.findViewById(R.id.shared_list).getVisibility());
        // delete from a row
        a.shared.addAll(java.util.Arrays.asList(A1), "t"); a.refreshSharedCard();
        android.view.ViewGroup row = (android.view.ViewGroup) ((android.view.ViewGroup) a.findViewById(R.id.shared_list)).getChildAt(0);
        row.getChildAt(1).performClick();
        org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); ShadowLooper.idleMainLooper();
        assertEquals(1, a.shared.size());
        // the last one: the card disappears
        a.findViewById(R.id.shared_delete).performClick();
        org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick(); ShadowLooper.idleMainLooper();
        assertEquals(View.GONE, a.findViewById(R.id.shared_card).getVisibility());
    }
    @Test public void leavingTheAppStopsPlaybackAndSavesPosition() {
        MainActivity a = open();
        a.shared.addAll(java.util.Arrays.asList(A1), "t"); a.playStandalone(A1);
        a.started = true; a.playing = true; a.lastPos = 77;
        a.onPause();
        assertFalse(a.playing);
        assertEquals(77, a.shared.find(A1).pos, 0.01);
    }
    @Test public void loadFinishingAfterLeavingTheAppStaysPaused() {
        MainActivity a = open();
        a.shared.addAll(java.util.Arrays.asList(A1), "t"); a.playStandalone(A1);
        a.onPause();   // user leaves while "Loading part 1"
        assertTrue(a.bg);
        a.onPlayerEvent("{\"t\":\"" + a.token + "\",\"e\":\"started\"}");   // the load completes in the background
        assertTrue(a.started);
        assertFalse(a.playing);
        a.onResume();
        assertFalse(a.bg);
        a.onPlayerEvent("{\"t\":\"" + a.token + "\",\"e\":\"continued\"}");
        assertTrue(a.playing);   // in the foreground, normal behaviour is unchanged
    }
    @Test public void nativeLoadFinishingAfterLeavingTheAppDoesNotAutoplay() {
        MainActivity a = open();
        a.shared.addAll(java.util.Arrays.asList(A1), "t"); a.playStandalone(A1);
        FbResolver.Result r = new FbResolver.Result(); r.muxedSd = "https://example.invalid/v.mp4";
        a.onPause();   // user pressed Home while loading; the resolver then answers
        a.startNative(r, 0, a.token, null);
        assertNotNull(a.player);
        assertFalse(a.player.getPlayWhenReady());
        a.onResume();   // returning does not start it by itself
        assertFalse(a.player.getPlayWhenReady());
        a.startNative(r, 0, a.token, null);   // a load that finishes in the foreground plays as before
        assertTrue(a.player.getPlayWhenReady());
    }
    @Test public void closingAFullScreenSharedVideoReturnsHomeAndDoesNotStartAnotherVideo() {
        MainActivity a = open();
        a.store.addAll(java.util.Arrays.asList("https://www.facebook.com/p/videos/2001/", "https://www.facebook.com/p/videos/2002/"), "Part %d");   // the user's playlist, set aside while a shared video plays
        a.shared.addAll(java.util.Arrays.asList(A1), "t"); a.playStandalone(A1);
        a.started = true; a.fullscreen = true;
        a.onBackPressed(); a.onBackPressed();   // first shows the controls if hidden, then closes the video
        if (a.findViewById(R.id.empty_panel).getVisibility() != View.VISIBLE) a.onBackPressed();
        assertEquals(View.VISIBLE, a.findViewById(R.id.empty_panel).getVisibility());
        a.currentError = null;   // a normal phone: no load error is showing
        int tok = a.token;
        a.onConfigurationChanged(a.getResources().getConfiguration());   // the portrait lock after full screen rotates the activity
        ShadowLooper.idleMainLooper();
        assertEquals(tok, a.token);   // go() was not called: no playlist video started
        assertEquals(View.VISIBLE, a.findViewById(R.id.empty_panel).getVisibility());
    }
    @Test public void portraitVideoUsesTheWholeWindowAndLandscapeKeepsTheRegion() {
        MainActivity a = open();
        layout(a);
        int W = a.rootView.getWidth(), H = a.rootView.getHeight();
        a.nativeMode = true; a.started = true; a.nVidW = 720; a.nVidH = 1280; a.applyLayout(); layout(a);
        assertEquals(H, a.videoBox.getLayoutParams().height); assertEquals(W, a.videoBox.getLayoutParams().width);
        a.nVidW = 1280; a.nVidH = 720; a.applyLayout();
        // his player: the 16:9 picture is a card inset 10dp from each edge
        int insetW = W - Math.round(20 * a.getResources().getDisplayMetrics().density);
        assertEquals(Math.round(insetW * 9f / 16f), a.videoBox.getLayoutParams().height);
        assertEquals(insetW, a.videoBox.getLayoutParams().width);
        a.nVidW = 720; a.nVidH = 1280; a.started = false; a.applyLayout();   // still loading: the usual region
        assertEquals(Math.round(insetW * 9f / 16f), a.videoBox.getLayoutParams().height);
    }
    @Test public void backWhileLoadingReturnsHomeInsteadOfLeavingTheApp() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        ShadowLooper.idleMainLooper(4000, TimeUnit.MILLISECONDS);
        a.shared.addAll(java.util.Arrays.asList(A1), "t"); a.playStandalone(A1);
        a.currentError = null; a.started = false; a.nativeMode = false;   // "Loading part 1": nothing has started yet
        assertTrue(a.emptyPanel.getVisibility() != View.VISIBLE);
        a.onBackPressed();
        if (a.emptyPanel.getVisibility() != View.VISIBLE) a.onBackPressed();   // the first press may only show the controls
        assertFalse("the app must not close", a.isFinishing());
        assertEquals(View.VISIBLE, a.emptyPanel.getVisibility());
    }
    @Test public void backOnALoadErrorReturnsHome() {
        MainActivity a = open();
        a.started = false; a.nativeMode = false; a.showError("x");
        a.onBackPressed();
        if (a.emptyPanel.getVisibility() != View.VISIBLE) a.onBackPressed();
        assertFalse(a.isFinishing());
        assertEquals(View.VISIBLE, a.emptyPanel.getVisibility());
    }
    @Test public void playThisListStartsPlayingInsteadOfGoingHome() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        ShadowLooper.idleMainLooper(4000, TimeUnit.MILLISECONDS);
        PlaylistStore.ListInfo l = a.store.createList("L2");
        a.makeCurrent(l.id); a.store.addAll(java.util.Arrays.asList(A1, A2), "Part %d");
        a.makeCurrent(a.store.lists.get(0).id);   // another list is current
        a.refreshHomeText(); assertEquals(View.VISIBLE, a.emptyPanel.getVisibility());
        a.showManageLinks(l); ShadowLooper.idleMainLooper();
        View root = org.robolectric.shadows.ShadowDialog.getLatestDialog().getWindow().getDecorView();
        View use = findByText(root, android.widget.Button.class, a.getString(R.string.links_use));   // the rebuilt pill carries a play glyph before the label
        assertNotNull(use);
        int tok = a.token;
        use.performClick(); ShadowLooper.idleMainLooper();
        assertEquals(l.id, a.store.curId);
        assertNotEquals("go() ran: the list starts loading", tok, a.token);
        assertTrue("the player screen is up, not Home", a.emptyPanel.getVisibility() != View.VISIBLE);
    }
    @Test public void homeHasNoExtraListButtonNextToSettings() {
        MainActivity a = open();
        assertEquals(0, a.getResources().getIdentifier("btn_empty_add", "id", a.getPackageName()));
        assertNotNull(a.findViewById(R.id.home_settings));
        a.showHome();
        android.view.ViewGroup row = (android.view.ViewGroup) a.findViewById(R.id.home_settings).getParent();
        assertEquals(3, row.getChildCount());   // his home bar: settings, the app title, and the one list button
    }
    static View findByText(View root, Class<?> cls, String label) {
        if (cls.isInstance(root) && root instanceof android.widget.TextView
                && ((android.widget.TextView) root).getText().toString().contains(label)) return root;
        if (root instanceof android.view.ViewGroup)
            for (int i = 0; i < ((android.view.ViewGroup) root).getChildCount(); i++) {
                View v = findByText(((android.view.ViewGroup) root).getChildAt(i), cls, label);
                if (v != null) return v;
            }
        return null;
    }
}
