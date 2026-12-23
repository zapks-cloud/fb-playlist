package com.zaid.fbplaylist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Reading one video's picture address out of the page the player already reads. */
public class ThumbsTest {
    @Test public void readsTheOgImageTag() {
        String html = "<html><head><meta property=\"og:image\" content=\"https://scontent.xx.fbcdn.net/v/t15/p100.jpg?oe=1&amp;oh=2\" />"
            + "<meta property=\"og:title\" content=\"x\" /></head></html>";
        assertEquals("https://scontent.xx.fbcdn.net/v/t15/p100.jpg?oe=1&oh=2", Thumbs.thumbUrl(html));
    }

    @Test public void readsTheTagWhenContentComesFirst() {
        String html = "<meta content=\"https://scontent.xx.fbcdn.net/v/a.jpg\" property=\"og:image\">";
        assertEquals("https://scontent.xx.fbcdn.net/v/a.jpg", Thumbs.thumbUrl(html));
    }

    @Test public void fallsBackToThePageThumbnailData() {
        String html = "{\"preferred_thumbnail\":{\"image\":{\"uri\":\"https:\\/\\/scontent.xx.fbcdn.net\\/v\\/t15\\/t39.30808-1\\/x.jpg\"}}}";
        assertEquals("https://scontent.xx.fbcdn.net/v/t15/t39.30808-1/x.jpg", Thumbs.thumbUrl(html));
    }

    @Test public void refusesAnythingOffFacebookCdn() {
        assertNull(Thumbs.thumbUrl("<meta property=\"og:image\" content=\"https://evil.example/x.jpg\">"));
        assertNull(Thumbs.thumbUrl("<meta property=\"og:image\" content=\"http://scontent.xx.fbcdn.net/x.jpg\">"));
        assertNull(Thumbs.thumbUrl("no picture here"));
        assertNull(Thumbs.thumbUrl(null));
    }

    @Test public void fileKeyIsSafeAndStable() {
        assertEquals("123456789", Thumbs.safe(PlaylistStore.keyOf("https://www.facebook.com/watch/?v=123456789")));
        assertEquals("x", Thumbs.safe(""));
    }
}
