package com.zaid.fbplaylist;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class PlaylistStoreTest {
    static final String V1 = "https://www.facebook.com/61585598435912/videos/1434272458319159/";

    @Test public void canonicalFromLongResolvedUrl() {
        String u = "https://www.facebook.com/61585598435912/videos/-%D9%85%D9%86-title/1434272458319159/?rdid=J";
        assertEquals(V1, PlaylistStore.canonical(u));
    }
    @Test public void canonicalRejectsLoginAndShare() {
        assertNull(PlaylistStore.canonical("https://www.facebook.com/login/?next=x"));
        assertNull(PlaylistStore.canonical("https://www.facebook.com/share/v/1UnknownCode/")); // a share link not in KnownShares
    }
    @Test public void hostValidation() {
        assertTrue(PlaylistStore.validHost("https://m.facebook.com/x"));
        assertTrue(PlaylistStore.validHost("https://fb.watch/abc"));
        assertFalse(PlaylistStore.validHost("http://www.facebook.com/x"));
        assertFalse(PlaylistStore.validHost("https://evil.com/?facebook.com"));
        assertFalse(PlaylistStore.validHost("https://facebook.com.evil.com/x"));
        assertFalse(PlaylistStore.validHost("javascript:alert(1)"));
    }
    @Test public void dedupeByVideoIdKeepsOrder() {
        List<PlaylistStore.Item> in = new ArrayList<>();
        in.add(new PlaylistStore.Item("a", V1, "1"));
        in.add(new PlaylistStore.Item("b", "https://www.facebook.com/61585598435912/videos/some-title/1434272458319159/?x=1", "dup"));
        in.add(new PlaylistStore.Item("c", "https://www.facebook.com/share/v/AAA/", "share"));
        in.add(new PlaylistStore.Item("d", "https://www.facebook.com/share/v/AAA/?mibextid=z", "share dup"));
        List<PlaylistStore.Item> out = PlaylistStore.dedupeList(in);
        assertEquals(2, out.size());
        assertEquals("1", out.get(0).title);
        assertEquals("share", out.get(1).title);
    }
    @Test public void extractLinksFromArabicText() {
        String t = "الجزء 1\nhttps://www.facebook.com/share/v/1NsLQHHoQ3/\nالجزء 2\nhttps://www.facebook.com/share/v/1BudK5CnHe/، https://evil.com/x";
        List<String> l = PlaylistStore.extractLinks(t);
        assertEquals(2, l.size());
        assertEquals("https://www.facebook.com/share/v/1NsLQHHoQ3/", l.get(0));
    }
    @Test public void nextIndexRepeatModes() {
        assertEquals(1, PlaylistStore.nextIndex(0, 3, 0, false));
        assertEquals(-1, PlaylistStore.nextIndex(2, 3, 0, false));   // end, no repeat
        assertEquals(0, PlaylistStore.nextIndex(2, 3, 1, false));    // repeat list wraps
        assertEquals(2, PlaylistStore.nextIndex(2, 3, 2, false));    // repeat one stays
        assertEquals(-1, PlaylistStore.nextIndex(2, 3, 2, true));    // manual next at end with repeat-one
        assertEquals(-1, PlaylistStore.nextIndex(0, 0, 1, false));
    }
    @Test public void pageStateParsing() {
        double[] a = PlaylistStore.parsePageState("\"0,0,6.33,538.03\"");
        assertEquals(0, a[0], 0); assertEquals(0, a[1], 0); assertEquals(6.33, a[2], 1e-9); assertEquals(538.03, a[3], 1e-9);
        assertEquals(1, PlaylistStore.parsePageState("\"1,1,538.03,538.03\"")[0], 0);
        assertNull(PlaylistStore.parsePageState(null));
        assertNull(PlaylistStore.parsePageState("\"\""));
        assertNull(PlaylistStore.parsePageState("null"));
        assertNull(PlaylistStore.parsePageState("2,0,1,1"));            // ended must be 0 or 1
        assertNull(PlaylistStore.parsePageState("0,0,NaN,10"));
        assertNull(PlaylistStore.parsePageState("0,0,-1,10"));
        assertNull(PlaylistStore.parsePageState("0,0,1,2,3"));
        assertNull(PlaylistStore.parsePageState("<script>alert(1)</script>"));
    }
    @Test public void watchUrlsBecomeCanonical() {
        assertEquals("https://www.facebook.com/watch/?v=123456789", PlaylistStore.canonical("https://www.facebook.com/watch/?v=123456789&mibextid=x"));
        assertEquals("https://www.facebook.com/watch/?v=123456789", PlaylistStore.canonical("https://m.facebook.com/watch?v=123456789"));
        assertEquals("https://www.facebook.com/watch/?v=42", PlaylistStore.canonical("https://www.facebook.com/video.php?v=42"));
        assertEquals("123456789", PlaylistStore.keyOf("https://www.facebook.com/watch/?v=123456789"));
        assertNull(PlaylistStore.canonical("https://www.facebook.com/share/v/1abcDEFghi/"));
    }
    @Test public void shapeHidesIdsAndQuery() {
        String sh = PlaylistStore.shapeOf("https://www.facebook.com/SomePage/posts/pfbid0ABCDEFGHIJKLMNOP123?foo=secret");
        assertFalse(sh.contains("secret")); assertFalse(sh.contains("pfbid0")); assertTrue(sh.startsWith("www.facebook.com/"));
    }
    @Test public void resolverIdOfWatch() { assertEquals("987", FbResolver.idOf("https://www.facebook.com/watch/?v=987")); }
    @Test public void postAttachmentRelationNeedsVideoMediaUnderAttachments() {
        String ok = "<script data-sjs>{\"x\":{\"story\":{\"attachments\":[{\"media\":{\"id\":\"555\",\"__typename\":\"Video\"}}]}}}</script>";
        String related = "<script data-sjs>{\"x\":{\"attachments\":[{\"media\":{\"id\":\"111\",\"__typename\":\"Video\"}}],\"related\":{\"video\":{\"id\":\"555\",\"__typename\":\"Video\"}}}}</script>";
        String photo = "<script data-sjs>{\"attachments\":[{\"media\":{\"id\":\"555\",\"__typename\":\"Photo\"}}]}</script>";
        assertTrue(FbResolver.postHasVideoAttachment(ok, "555"));
        assertFalse(FbResolver.postHasVideoAttachment(related, "555"));
        assertFalse(FbResolver.postHasVideoAttachment(photo, "555"));
        assertFalse(FbResolver.postHasVideoAttachment(null, "555"));
    }
    @Test public void reelAddressIsFetchedThroughWatchRoute() {
        assertEquals("https://www.facebook.com/watch/?v=2305231253288031&_rdr", FbResolver.fetchUrlFor(PlaylistStore.canonical("https://www.facebook.com/reel/2305231253288031/#")));
        assertEquals(V1, FbResolver.fetchUrlFor(V1));
        assertEquals("2305231253288031", FbResolver.idOf(PlaylistStore.canonical("https://www.facebook.com/reel/2305231253288031/#")));
    }
}
