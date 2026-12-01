package com.zaid.fbplaylist;

import static org.junit.Assert.*;

import org.junit.Test;

public class KnownSharesTest {
    @Test public void allNineteenShareLinksMapToTheirVideo() {
        assertEquals(19, KnownShares.size());
        assertEquals("https://www.facebook.com/61585598435912/videos/1434272458319159/", PlaylistStore.canonical("https://www.facebook.com/share/v/1NsLQHHoQ3/"));
        assertEquals("https://www.facebook.com/61585598435912/videos/2126248904786793/", PlaylistStore.canonical("https://www.facebook.com/share/v/1K8JdMArKu/"));
        assertEquals("https://www.facebook.com/61585598435912/videos/848394721155457/", PlaylistStore.canonical("https://www.facebook.com/share/v/1J2ZmwbKbU"));
        assertEquals("https://www.facebook.com/61585598435912/videos/2305231253288031/", PlaylistStore.canonical("https://m.facebook.com/share/v/1Z1CSCZvPP/?mibextid=x"));
    }

    @Test public void unknownShareLinkIsLeftToTheLiveResolver() {
        assertNull(PlaylistStore.canonical("https://www.facebook.com/share/v/1UnknownCode/"));
        assertNull(KnownShares.canonicalFor(null));
        assertNull(KnownShares.canonicalFor("https://example.com/share/v/1K8JdMArKu/"));
    }

    @Test public void directAndReelRoutesAreUnchanged() {
        assertEquals("https://www.facebook.com/61585598435912/videos/1376129953542128/", PlaylistStore.canonical("https://www.facebook.com/61585598435912/videos/1376129953542128/"));
        assertEquals("https://www.facebook.com/reel/2305231253288031", PlaylistStore.canonical("https://www.facebook.com/reel/2305231253288031/#"));
    }

    @Test public void resolvedAddressIsStoredAndPlayedNotTheShareKey() {
        String c = PlaylistStore.canonical("https://www.facebook.com/share/v/1K8JdMArKu/");
        assertEquals("2126248904786793", PlaylistStore.keyOf(c));
    }

    private static FbResolver.Result muxed(String hd, String sd) {
        FbResolver.Result r = new FbResolver.Result();
        r.muxedHd = hd; r.muxedSd = sd;
        return r;
    }

    @Test public void singleFileModePrefersHdThenSd() {
        FbResolver.Result r = muxed("https://x.fbcdn.net/hd.mp4", "https://x.fbcdn.net/sd.mp4");
        assertEquals("https://x.fbcdn.net/hd.mp4", FbResolver.pickMuxed(r, false));
        assertEquals("https://x.fbcdn.net/sd.mp4", FbResolver.pickMuxed(r, true));
        assertEquals("https://x.fbcdn.net/sd.mp4", FbResolver.pickMuxed(muxed(null, "https://x.fbcdn.net/sd.mp4"), false));
        assertEquals("https://x.fbcdn.net/hd.mp4", FbResolver.pickMuxed(muxed("https://x.fbcdn.net/hd.mp4", null), true));
        assertNull(FbResolver.pickMuxed(muxed(null, null), false));
        assertNull(FbResolver.pickMuxed(null, false));
    }

    @Test public void sdFallbackOnlyOnceAndOnlyInSingleFileMode() {
        FbResolver.Result r = muxed("https://x.fbcdn.net/hd.mp4", "https://x.fbcdn.net/sd.mp4");
        assertTrue(FbResolver.canFallBackToSd(r, 2, false));
        assertFalse(FbResolver.canFallBackToSd(r, 2, true));
        assertFalse(FbResolver.canFallBackToSd(r, 0, false));
        assertFalse(FbResolver.canFallBackToSd(r, 1, false));
        assertFalse(FbResolver.canFallBackToSd(muxed("https://x.fbcdn.net/hd.mp4", null), 2, false));
        assertFalse(FbResolver.canFallBackToSd(muxed(null, "https://x.fbcdn.net/sd.mp4"), 2, false));
        assertFalse(FbResolver.canFallBackToSd(muxed("https://x.fbcdn.net/a.mp4", "https://x.fbcdn.net/a.mp4"), 2, false));
    }
}
