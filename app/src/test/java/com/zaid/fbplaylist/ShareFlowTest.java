package com.zaid.fbplaylist;

import static org.junit.Assert.*;
import android.content.Intent;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

/** Runs the real MainActivity: a shared video plays alone, lists stay intact, and the share is handled once. Real playback needs a device. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = android.app.Application.class)
public class ShareFlowTest {
    static Intent share(String text) { Intent i = new Intent(Intent.ACTION_SEND); i.setType("text/plain"); i.putExtra(Intent.EXTRA_TEXT, text); return i; }
    static final String A = "https://www.facebook.com/watch/?v=111111111111";
    static final String B = "https://www.facebook.com/watch/?v=222222222222";

    @Test public void shareStartsSingleVideo_listUntouched_homeRestoresIt() {
        MainActivity plain = Robolectric.buildActivity(MainActivity.class).setup().get();
        int n = plain.store.items.size();
        plain.store.setResume(5, 123);
        MainActivity a = Robolectric.buildActivity(MainActivity.class, share("see " + A)).setup().get();
        ShadowLooper.idleMainLooper();
        assertTrue(a.store.single);
        assertEquals(1, a.store.items.size());
        assertEquals(0, a.idx);
        assertTrue(a.loadingView.getVisibility() == View.VISIBLE || a.statePanel.getVisibility() == View.VISIBLE);
        assertEquals(View.GONE, a.findViewById(R.id.btn_list).getVisibility());
        // stored data still has the full list and the old resume point
        PlaylistStore fresh = new PlaylistStore(a, a.getSharedPreferences("pl", android.content.Context.MODE_PRIVATE), "x");
        assertEquals(n, fresh.items.size());
        assertEquals(5, fresh.resumeIdx(fresh.curId));
        // going home brings the real list back
        a.showHome();
        assertFalse(a.store.single);
        assertEquals(n, a.store.items.size());
        assertEquals(5, a.idx);
        assertEquals(View.VISIBLE, a.findViewById(R.id.btn_list).getVisibility());
    }

    @Test public void newShareWhileOpenReplacesIt_noLinkChangesNothing_sameIntentIgnored() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class, share(A)).setup().get();
        ShadowLooper.idleMainLooper();
        int n = new PlaylistStore(a, a.getSharedPreferences("pl", android.content.Context.MODE_PRIVATE), "x").items.size();
        String first = a.store.items.get(0).url;
        a.onNewIntent(share(B));
        assertTrue(a.store.single);
        assertEquals(1, a.store.items.size());
        assertNotEquals(first, a.store.items.get(0).url);

        a.onNewIntent(share("text https://example.com"));        // no valid link: player unchanged
        assertEquals(1, a.store.items.size());
        assertTrue(a.store.items.get(0).url.contains("222222222222"));

        Intent again = share(A);
        a.onNewIntent(again);
        assertTrue(a.store.items.get(0).url.contains("111111111111"));
        a.onNewIntent(share(B));
        a.handleShare(again);                                    // already handled (recreate): ignored
        assertTrue(a.store.items.get(0).url.contains("222222222222"));
        a.showHome();
        assertEquals(n, a.store.items.size());
    }

    @Test public void resumePointOfTheListIsStoredBeforeSingleModeStartsAndSurvivesIt() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        a.idx = 3; a.lastPos = 77.5;          // what the player tick / page events keep up to date
        a.onNewIntent(share(A));
        PlaylistStore fresh = new PlaylistStore(a, a.getSharedPreferences("pl", android.content.Context.MODE_PRIVATE), "x");
        assertEquals(3, fresh.resumeIdx(fresh.curId));
        assertEquals(77.5f, fresh.resumePos(fresh.curId), 0.01f);
        a.showHome();                          // leaving single mode must not overwrite it
        fresh = new PlaylistStore(a, a.getSharedPreferences("pl", android.content.Context.MODE_PRIVATE), "x");
        assertEquals(3, fresh.resumeIdx(fresh.curId));
        assertEquals(77.5f, fresh.resumePos(fresh.curId), 0.01f);
        assertEquals(3, a.idx);
    }

    @Test public void singleErrorsNeverMentionNextAndAllVisibleActionsAre48dp() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class, share(A)).setup().get();
        ShadowLooper.idleMainLooper();
        String next = a.getString(R.string.skip_next);
        String[] msgs = {a.getString(R.string.err_load), a.getString(R.string.err_login), a.getString(R.string.err_embed), a.getString(R.string.err_page), a.getString(R.string.err_native_none), a.getString(R.string.err_native_net), a.getString(R.string.err_invalid), a.getString(R.string.err_resolve)};
        int[] kinds = {MainActivity.ERR_NET, MainActivity.ERR_LOGIN, MainActivity.ERR_EMBED, MainActivity.ERR_EMBED, MainActivity.ERR_NET, MainActivity.ERR_NET, MainActivity.ERR_INVALID, MainActivity.ERR_RESOLVE};
        float d = a.getResources().getDisplayMetrics().density;
        for (int i = 0; i < msgs.length; i++) {
            a.showError(msgs[i], kinds[i]);
            String shown = ((android.widget.TextView) a.findViewById(R.id.state_msg)).getText().toString();
            assertFalse("msg " + i + ": " + shown, shown.contains("التالي") || shown.toLowerCase().contains("next"));
            assertEquals(View.GONE, a.findViewById(R.id.btn_err_next).getVisibility());
            View root = a.getWindow().getDecorView();
            root.measure(View.MeasureSpec.makeMeasureSpec(Math.round(360 * d), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(Math.round(800 * d), View.MeasureSpec.EXACTLY));
            root.layout(0, 0, root.getMeasuredWidth(), root.getMeasuredHeight());
            for (int id : new int[]{R.id.btn_retry, R.id.btn_open_fb, R.id.btn_err_home2}) {
                View b = a.findViewById(id);
                if (b.isShown()) assertTrue("button " + id + " h=" + b.getHeight() / d, b.getHeight() >= Math.round(48 * d));
            }
        }
        // playlist copy is unchanged outside single mode
        a.showHome();
        a.showError(a.getString(R.string.err_embed), MainActivity.ERR_EMBED);
        assertEquals(a.getString(R.string.err_embed), ((android.widget.TextView) a.findViewById(R.id.state_msg)).getText().toString());
    }
}
