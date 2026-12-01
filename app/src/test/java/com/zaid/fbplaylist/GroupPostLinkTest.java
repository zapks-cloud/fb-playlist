package com.zaid.fbplaylist;

import static org.junit.Assert.*;

import org.junit.Test;

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner.class)
@org.robolectric.annotation.Config(sdk = 34, application = android.app.Application.class)
public class GroupPostLinkTest {
    static final String PERMA = "https://www.facebook.com/groups/1354650306645459/permalink/1354658206644669/";

    @Test public void groupPermalinkGivesPostId() {
        assertArrayEquals(new String[]{"1354658206644669", null}, StoryPost.idsOf(PERMA));
        assertArrayEquals(new String[]{"1354658206644669", null}, StoryPost.idsOf("https://m.facebook.com/groups/1354650306645459/permalink/1354658206644669"));
        assertArrayEquals(new String[]{"1354658206644669", null}, StoryPost.idsOf("https://www.facebook.com/groups/1354650306645459/posts/1354658206644669/?comment_id=1"));
    }
    @Test public void otherAddressesStillRejected() {
        assertNull(StoryPost.idsOf("https://example.com/groups/1354650306645459/permalink/1354658206644669/"));
        assertNull(StoryPost.idsOf("https://www.facebook.com/groups/1354650306645459/"));
        assertNull(StoryPost.idsOf("https://www.facebook.com/groups/1354650306645459/permalink/abc/"));
        assertNull(StoryPost.idsOf("https://www.facebook.com/login/?next=" + PERMA));
    }
    @Test public void permalinkIsNotADirectVideoSoItGoesThroughThePostResolver() {
        assertNull(PlaylistStore.canonical(PERMA));
        assertEquals(1, PlaylistStore.extractLinks("شوف " + PERMA).size());
    }
    @Test public void foundVideoPlaysAsWatchAddress() {
        assertEquals("https://www.facebook.com/watch/?v=999999999", StoryPost.canonicalFor(null, "999999999"));
    }

    /** The user saw the generic error with no detail: two 25 s timers raced and the generic one won. */
    @Test public void unresolvedGroupLinkEndsWithTheResolveErrorThatShowsWhatWasSeen() {
        android.content.Intent in = new android.content.Intent(android.content.Intent.ACTION_SEND);
        in.setType("text/plain"); in.putExtra(android.content.Intent.EXTRA_TEXT, PERMA);
        MainActivity a = org.robolectric.Robolectric.buildActivity(MainActivity.class, in).setup().get();
        org.robolectric.shadows.ShadowLooper.idleMainLooper();
        assertNull(PlaylistStore.canonical(a.store.items.get(a.idx).url));
        a.bridgeOk = true; a.currentError = null; a.go(a.idx, 0); a.currentError = null;
        org.robolectric.shadows.ShadowLooper.idleMainLooper(30000, java.util.concurrent.TimeUnit.MILLISECONDS);
        String shown = ((android.widget.TextView) a.findViewById(R.id.state_msg)).getText().toString();
        assertTrue("resolve error with page shape expected, got: " + shown, shown.contains("["));
    }
}
