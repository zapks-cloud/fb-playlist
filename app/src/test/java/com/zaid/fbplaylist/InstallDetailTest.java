package com.zaid.fbplaylist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class InstallDetailTest {
    @Test public void detailNamesTheStage() {
        Exception e = new Updater.InstallException("commit", new IllegalStateException("Session has open streams"));
        String d = Updater.detailOf(e);
        assertTrue(d, d.startsWith("commit: IllegalStateException"));
        assertTrue(d, d.contains("open streams"));
    }
    @Test public void detailOfPlainException() {
        assertEquals("IOException disk", Updater.detailOf(new java.io.IOException("disk")));
    }
}
