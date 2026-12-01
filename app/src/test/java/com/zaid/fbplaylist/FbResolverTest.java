package com.zaid.fbplaylist;

import static org.junit.Assert.*;
import org.junit.Test;

public class FbResolverTest {
    // Stand-in page with the same structure as a real public video page: data-sjs JSON blocks,
    // all_video_dash_prefetch_representations (representations with base_url), videoDeliveryLegacyFields.
    // Hosts and ids are made up; no real signed links are kept in the repo.
    static String page(String id, String extra) {
        String reps = "{\"video_id\":\"" + id + "\",\"representations\":["
            + "{\"representation_id\":\"1v\",\"mime_type\":\"video/mp4\",\"codecs\":\"vp09.00.21.08\",\"base_url\":\"https:\\/\\/video-x.xx.fbcdn.net\\/v\\/360.mp4?oe=1\",\"bandwidth\":\"466157\",\"height\":\"640\",\"width\":\"360\",\"segments\":[{\"start\":0,\"end\":817},{\"start\":818,\"end\":2145},{\"start\":2146,\"end\":9999}]},"
            + "{\"representation_id\":\"2v\",\"mime_type\":\"video/mp4\",\"codecs\":\"vp09.00.31.08\",\"base_url\":\"https:\\/\\/video-x.xx.fbcdn.net\\/v\\/540.mp4?oe=1\",\"bandwidth\":\"1088647\",\"height\":\"960\",\"width\":\"540\"},"
            + "{\"representation_id\":\"3v\",\"mime_type\":\"video/mp4\",\"codecs\":\"vp09.00.31.08\",\"base_url\":\"https:\\/\\/video-x.xx.fbcdn.net\\/v\\/720.mp4?oe=1\",\"bandwidth\":\"1971852\",\"height\":\"1280\",\"width\":\"720\"},"
            + "{\"representation_id\":\"4a\",\"mime_type\":\"audio/mp4\",\"codecs\":\"mp4a.40.5\",\"base_url\":\"https:\\/\\/video-x.xx.fbcdn.net\\/v\\/audio.m4a?oe=1\",\"bandwidth\":\"49195\",\"segments\":[{\"start\":0,\"end\":823},{\"start\":824,\"end\":4083}]}"
            + extra + "]}";
        String blk1 = "{\"require\":[{\"extensions\":{\"all_video_dash_prefetch_representations\":[" + reps + "]}}]}";
        String blk2 = "{\"media\":{\"id\":\"" + id + "\",\"playable_duration_in_ms\":538029,\"videoDeliveryLegacyFields\":{\"browser_native_sd_url\":\"https:\\/\\/video-x.xx.fbcdn.net\\/v\\/sd.mp4\",\"browser_native_hd_url\":\"https:\\/\\/video-x.xx.fbcdn.net\\/v\\/hd.mp4\"}}}";
        return "<html><script type=\"application/json\" data-sjs>" + blk1 + "</script><script data-sjs>" + blk2 + "</script></html>";
    }

    @Test public void parsesRealStructure() throws Exception {
        FbResolver.Result r = FbResolver.parse(page("111", ""), "111");
        assertEquals(3, r.video.size());
        assertEquals("\u2066720\u00D71280\u2069", r.video.get(0).label());   // portrait: labelled by real pixels
        assertEquals("\u2066360\u00D7640\u2069", r.video.get(2).label());
        assertNotNull(r.audioUrl);
        assertTrue(r.audioUrl.contains("audio.m4a"));
        assertNotNull(r.muxedHd);
        assertTrue(r.usable());
    }

    @Test public void rejectsOtherVideoId() {
        try { FbResolver.parse(page("111", ""), "222"); fail(); }
        catch (FbResolver.Failure f) { assertEquals(FbResolver.NONE, f.kind); }
    }

    @Test public void dropsForeignHostsAndBadSchemes() throws Exception {
        String evil = ",{\"representation_id\":\"9v\",\"mime_type\":\"video/mp4\",\"base_url\":\"https:\\/\\/evil.example\\/x.mp4\",\"bandwidth\":\"9\",\"height\":\"1080\",\"width\":\"608\"}"
            + ",{\"representation_id\":\"8v\",\"mime_type\":\"video/mp4\",\"base_url\":\"http:\\/\\/video-x.xx.fbcdn.net\\/x.mp4\",\"bandwidth\":\"9\",\"height\":\"1080\",\"width\":\"608\"}"
            + ",{\"representation_id\":\"7v\",\"mime_type\":\"video/mp4\",\"base_url\":\"https:\\/\\/fbcdn.net@evil.example\\/x.mp4\",\"bandwidth\":\"9\",\"height\":\"1080\",\"width\":\"608\"}";
        FbResolver.Result r = FbResolver.parse(page("111", evil), "111");
        assertEquals(3, r.video.size());
        assertEquals(1280, r.video.get(0).h);
    }

    @Test public void noMediaIsNone() {
        try { FbResolver.parse("<html>please log in</html>", "111"); fail(); }
        catch (FbResolver.Failure f) { assertEquals(FbResolver.NONE, f.kind); }
        try { FbResolver.parse("<script data-sjs>{not json</script>", "111"); fail(); }
        catch (FbResolver.Failure f) { assertEquals(FbResolver.NONE, f.kind); }
    }

    @Test public void choosesQuality() throws Exception {
        FbResolver.Result r = FbResolver.parse(page("111", ""), "111");
        assertEquals(1280, FbResolver.choose(r, 0).h);        // default: highest
        assertEquals(960, FbResolver.choose(r, 1000).h);      // saved 1000: largest not above
        assertEquals(640, FbResolver.choose(r, 300).h);       // nothing below: lowest
    }

    @Test public void mediaHostRules() {
        assertTrue(FbResolver.validMedia("https://video-sea5-1.xx.fbcdn.net/o1/v/x.mp4"));
        assertFalse(FbResolver.validMedia("http://video.xx.fbcdn.net/x.mp4"));
        assertFalse(FbResolver.validMedia("https://fbcdn.net.evil.com/x.mp4"));
        assertFalse(FbResolver.validMedia("https://user@video.xx.fbcdn.net/x.mp4"));
        assertFalse(FbResolver.validMedia("file:///etc/passwd"));
    }

    @Test public void idFromCanonical() {
        assertEquals("2402313543548494", FbResolver.idOf("https://www.facebook.com/61585598435912/videos/2402313543548494/"));
        assertEquals("123", FbResolver.idOf("https://www.facebook.com/reel/123"));
        assertNull(FbResolver.idOf("https://www.facebook.com/share/v/abc/"));
    }

    @Test public void buildsDashManifestFromRanges() throws Exception {
        FbResolver.Result r = FbResolver.parse(page("111", ""), "111");
        assertEquals(538029, r.durationMs);
        assertTrue(r.dashOk());   // only the 360x640 stand-in track carries ranges
        String m = FbResolver.buildMpd(r);
        assertTrue(m.contains("indexRange=\"818-2145\""));
        assertTrue(m.contains("<Initialization range=\"0-817\"/>"));
        assertTrue(m.contains("indexRange=\"824-4083\""));
        assertTrue(m.contains("PT538.029S"));
        assertTrue(m.contains("width=\"360\" height=\"640\""));
        assertFalse(m.contains("540.mp4"));   // track without ranges is not put in the manifest
    }

    @Test public void noDashWithoutDurationOrRanges() throws Exception {
        FbResolver.Result r = FbResolver.parse(page("111", ""), "111");
        r.durationMs = -1;
        assertFalse(r.dashOk());
    }
}
