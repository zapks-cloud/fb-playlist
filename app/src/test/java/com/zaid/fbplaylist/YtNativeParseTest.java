package com.zaid.fbplaylist;

import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class YtNativeParseTest {
    @Test public void realPlayerAnswerBecomesPlayableResult() throws Exception {
        String j = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(getClass().getClassLoader().getResource("yt_player_vr.json").toURI())), "UTF-8");
        org.json.JSONObject d = new org.json.JSONObject(j);
        FbResolver.Result r = YtNative.parse("dQw4w9WgXcQ", d, d.getJSONObject("streamingData"));
        assertNotNull(r);
        assertTrue(r.durationMs > 100000);
        assertTrue(r.video.size() >= 3);
        assertTrue(r.video.get(0).h > r.video.get(r.video.size() - 1).h);
        assertTrue(r.video.get(0).h <= 1080);
        assertTrue(r.video.get(0).hasRanges());
        assertTrue(r.dashOk());
        assertTrue(r.audioCodecs.startsWith("mp4a"));
    }
}
