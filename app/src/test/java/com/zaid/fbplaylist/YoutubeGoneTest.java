package com.zaid.fbplaylist;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** YouTube is no longer part of the app: its links are recognised only so an old entry can be refused with a clear message. */
public class YoutubeGoneTest {
    @Test public void recognisesYoutubeLinksSoTheyCanBeRefused() {
        assertTrue(PlaylistStore.isYoutube("https://www.youtube.com/watch?v=dQw4w9WgXcQ"));
        assertTrue(PlaylistStore.isYoutube("https://youtu.be/dQw4w9WgXcQ"));
        assertTrue(PlaylistStore.isYoutube("https://m.youtube.com/shorts/dQw4w9WgXcQ"));
        assertTrue(PlaylistStore.isYoutube("https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ"));
    }

    @Test public void facebookLinksAreNotYoutube() {
        assertFalse(PlaylistStore.isYoutube("https://www.facebook.com/page/videos/123456789/"));
        assertFalse(PlaylistStore.isYoutube("https://fb.watch/abcDEF123/"));
        assertFalse(PlaylistStore.isYoutube(null));
    }

    @Test public void youtubeIsNoLongerAValidLink() {
        assertFalse(PlaylistStore.validLink("https://www.youtube.com/watch?v=dQw4w9WgXcQ"));
        assertFalse(PlaylistStore.validLink("https://youtu.be/dQw4w9WgXcQ"));
        assertTrue(PlaylistStore.validLink("https://www.facebook.com/watch/?v=123456789"));
    }
}
