package com.zaid.fbplaylist;

import static org.junit.Assert.*;
import org.junit.Test;

public class UpdaterTest {
    static final String H = "ab".repeat(32);
    @Test public void parseOk() {
        Updater.Info i = Updater.parse("{\"versionCode\":48,\"versionName\":\"7.11.0\",\"apkUrl\":\"https://example.com/a.apk\",\"sha256\":\"" + H.toUpperCase() + "\",\"notes\":\"x\"}");
        assertNotNull(i); assertEquals(48, i.versionCode); assertEquals(H, i.sha256);
        assertTrue(Updater.newer(i, 47)); assertFalse(Updater.newer(i, 48)); assertFalse(Updater.newer(null, 1));
    }
    @Test public void parseRejects() {
        assertNull(Updater.parse("{\"versionCode\":48,\"apkUrl\":\"http://example.com/a.apk\",\"sha256\":\"" + H + "\"}"));
        assertNull(Updater.parse("{\"versionCode\":48,\"apkUrl\":\"https://example.com/a.apk\",\"sha256\":\"abc\"}"));
        assertNull(Updater.parse("{\"versionCode\":0,\"apkUrl\":\"https://example.com/a.apk\",\"sha256\":\"" + H + "\"}"));
        assertNull(Updater.parse("{\"versionCode\":48,\"apkUrl\":\"https://u:p@example.com/a.apk\",\"sha256\":\"" + H + "\"}"));
        assertNull(Updater.parse("not json"));
        assertNull(Updater.parse("{\"apkUrl\":\"https://example.com/a.apk\",\"sha256\":\"" + H + "\"}"));
    }
    @Test public void httpsOnly() {
        assertTrue(Updater.httpsUrl("https://raw.githubusercontent.com/a/b/main/update.json"));
        assertFalse(Updater.httpsUrl("http://x.com/u.json")); assertFalse(Updater.httpsUrl("file:///sdcard/a")); assertFalse(Updater.httpsUrl(""));
    }
    @Test public void hash() throws Exception {
        java.io.File f = java.io.File.createTempFile("upd", ".bin");
        java.nio.file.Files.write(f.toPath(), "abc".getBytes());
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Updater.sha256(f));
    }
}
