package com.zaid.fbplaylist;

import static org.junit.Assert.*;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/** The YouTube page must carry the app identity (base URL = Referer) and get its values from the app, not from a query string. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class YoutubeEmbedTest {
    String asset() throws Exception {
        try (InputStream in = RuntimeEnvironment.getApplication().getAssets().open("yt.html"); ByteArrayOutputStream bo = new ByteArrayOutputStream()) {
            byte[] b = new byte[4096]; int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
            return bo.toString("UTF-8");
        }
    }

    @Test public void baseUrlIsAppIdentityOverHttps() {
        assertEquals("https://com.zaid.fbplaylist", MainActivity.YT_BASE);
    }

    @Test public void pageGetsValuesAndKeepsReferrerPolicy() throws Exception {
        String page = MainActivity.buildYtPage(asset(), "dQw4w9WgXcQ", 7, 83);
        assertTrue(page.contains("'dQw4w9WgXcQ'"));
        assertTrue(page.contains("TOKEN = '7'"));
        assertTrue(page.contains("parseFloat('83')"));
        assertFalse("all placeholders filled", page.contains("__YT_ID__") || page.contains("__YT_TOKEN__") || page.contains("__YT_POS__"));
        assertTrue(page.contains("strict-origin-when-cross-origin"));
        assertFalse("no noreferrer", page.toLowerCase().contains("noreferrer"));
        assertTrue(page.contains("https://www.youtube.com/iframe_api"));
    }

    @Test public void badIdIsRejectedBeforeItReachesThePage() throws Exception {
        String[] bad = {null, "", "short", "has space!!!", "x';alert(1)//", "aaaaaaaaaaaa"};
        for (String id : bad) {
            try { MainActivity.buildYtPage(asset(), id, 1, 0); fail("accepted " + id); } catch (IllegalArgumentException ok) { }
        }
    }

    @Test public void negativeResumeBecomesZero() throws Exception {
        assertTrue(MainActivity.buildYtPage(asset(), "dQw4w9WgXcQ", 1, -5).contains("parseFloat('0')"));
    }
}
