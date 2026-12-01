package com.zaid.fbplaylist;

import static org.junit.Assert.*;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.TextView;
import java.util.Arrays;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

/** Standalone shared videos: saved apart from the playlists, kept across restarts, shown on the home page. Real playback needs a device. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = android.app.Application.class)
public class SharedVideosTest {
    static final String A = ShareFlowTest.A, B = ShareFlowTest.B, C = "https://www.facebook.com/watch/?v=333333333333";

    SharedPreferences prefs() { return org.robolectric.RuntimeEnvironment.getApplication().getSharedPreferences("pl", Context.MODE_PRIVATE); }

    @Test public void firstLinkIsLastSharedAllLinksKeptDuplicatesMovedNotRepeated() {
        SharedVideos s = new SharedVideos(prefs());
        assertEquals(3, s.addAll(Arrays.asList(A, B, C), "t"));
        assertEquals(A, s.last().url); assertEquals(3, s.size());
        assertEquals(0, s.addAll(Arrays.asList(C), "t"));   // same link again
        assertEquals(3, s.size()); assertEquals(C, s.last().url);
        assertEquals(B, s.items.get(2).url);                  // order of the others kept
    }

    @Test public void survivesRestartAndKeepsFailedFlag() {
        SharedVideos s = new SharedVideos(prefs());
        s.addAll(Arrays.asList(A, B), "t"); s.setFailed(A, true);
        SharedVideos again = new SharedVideos(prefs());
        assertEquals(2, again.size()); assertEquals(A, again.last().url); assertTrue(again.last().failed);
        again.setFailed(A, false);
        assertFalse(new SharedVideos(prefs()).last().failed);
    }

    @Test public void shareSavesStandaloneShowsHomeCardAndLeavesListsAlone() {
        MainActivity plain = Robolectric.buildActivity(MainActivity.class).setup().get();
        plain.store.addAll(Arrays.asList("https://www.facebook.com/watch/?v=999999999999"), "p");
        int n = plain.store.items.size();
        MainActivity a = Robolectric.buildActivity(MainActivity.class, ShareFlowTest.share("a " + A + " b " + B)).setup().get();
        ShadowLooper.idleMainLooper();
        assertEquals(2, a.shared.size()); assertEquals(A, a.shared.last().url);
        a.showHome();
        View card = a.findViewById(R.id.shared_card);
        assertEquals(View.VISIBLE, card.getVisibility());
        assertTrue(((TextView) a.findViewById(R.id.shared_count)).getText().toString().contains("2"));
        assertEquals(View.VISIBLE, a.findViewById(R.id.shared_count).getVisibility());
        assertEquals(n, new PlaylistStore(a, a.getSharedPreferences("pl", Context.MODE_PRIVATE), "x").items.size());   // no playlist changed
        // closing and reopening the app: still there
        MainActivity b = Robolectric.buildActivity(MainActivity.class).setup().get();
        b.showHome();
        assertEquals(View.VISIBLE, b.findViewById(R.id.shared_card).getVisibility());
        // tapping the card plays it standalone without a new save
        b.findViewById(R.id.shared_card).performClick();
        assertTrue(b.store.single); assertEquals(A, b.store.items.get(0).url); assertEquals(2, b.shared.size());
    }

    @Test public void sameShareTwiceNoDuplicateRotationDoesNotSaveAgainInvalidTextChangesNothing() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class, ShareFlowTest.share(A)).setup().get();
        assertEquals(1, a.shared.size());
        a.onNewIntent(ShareFlowTest.share(A));
        assertEquals(1, a.shared.size());
        a.onNewIntent(ShareFlowTest.share("no link here"));
        assertEquals(1, a.shared.size());
        // the handled share intent is not saved again after a recreate
        assertFalse(ShareIntent.isFreshShare(a.getIntent()));
    }

    @Test public void failedShareShowsBadgeOnHomeAndIsNotAutoPlayed() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class, ShareFlowTest.share(A)).setup().get();
        ShadowLooper.idleMainLooper();
        a.showError(a.getString(R.string.err_load), MainActivity.ERR_NET);
        assertTrue(a.shared.last().failed);
        a.showHome();
        assertEquals(View.VISIBLE, a.findViewById(R.id.shared_failed).getVisibility());
        assertFalse(a.store.single);   // nothing started by itself
    }
}
