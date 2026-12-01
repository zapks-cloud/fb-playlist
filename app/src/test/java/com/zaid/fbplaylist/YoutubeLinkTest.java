package com.zaid.fbplaylist;

import static org.junit.Assert.*;

import java.util.List;
import org.junit.Test;

public class YoutubeLinkTest {
    @Test public void ids() {
        assertEquals("dQw4w9WgXcQ", PlaylistStore.youtubeId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"));
        assertEquals("dQw4w9WgXcQ", PlaylistStore.youtubeId("https://m.youtube.com/watch?feature=share&v=dQw4w9WgXcQ&t=5"));
        assertEquals("dQw4w9WgXcQ", PlaylistStore.youtubeId("https://youtu.be/dQw4w9WgXcQ?si=abc"));
        assertEquals("dQw4w9WgXcQ", PlaylistStore.youtubeId("https://www.youtube.com/shorts/dQw4w9WgXcQ"));
        assertEquals("dQw4w9WgXcQ", PlaylistStore.youtubeId("https://www.youtube.com/live/dQw4w9WgXcQ?feature=share"));
        assertEquals("dQw4w9WgXcQ", PlaylistStore.youtubeId("https://www.youtube.com/embed/dQw4w9WgXcQ"));
    }
    @Test public void rejects() {
        assertNull(PlaylistStore.youtubeId("http://www.youtube.com/watch?v=dQw4w9WgXcQ"));
        assertNull(PlaylistStore.youtubeId("https://www.youtube.com/watch?v=short"));
        assertNull(PlaylistStore.youtubeId("https://www.youtube.com/@channel"));
        assertNull(PlaylistStore.youtubeId("https://evil.com/watch?v=dQw4w9WgXcQ"));
        assertNull(PlaylistStore.youtubeId("https://youtube.com.evil.com/watch?v=dQw4w9WgXcQ"));
        assertNull(PlaylistStore.youtubeId("https://www.youtube.com/watch?v=dQw4w9WgXcQ\"><script>"));
        assertNull(PlaylistStore.youtubeId("https://www.facebook.com/x/videos/123/"));
        assertNull(PlaylistStore.canonical("https://youtu.be/dQw4w9WgXcQ"));
        assertFalse(PlaylistStore.validHost("https://youtu.be/dQw4w9WgXcQ"));
    }
    @Test public void extractAndKey() {
        List<String> l = PlaylistStore.extractLinks("شاهد https://youtu.be/dQw4w9WgXcQ?si=1 و https://www.facebook.com/reel/123456 و https://www.youtube.com/@x");
        assertEquals(2, l.size());
        assertEquals(PlaylistStore.keyOf("https://youtu.be/dQw4w9WgXcQ"), PlaylistStore.keyOf("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=9"));
        assertEquals("yt:dQw4w9WgXcQ", PlaylistStore.keyOf("https://youtu.be/dQw4w9WgXcQ"));
    }
}
