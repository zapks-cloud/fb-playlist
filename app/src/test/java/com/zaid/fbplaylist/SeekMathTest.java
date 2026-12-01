package com.zaid.fbplaylist;

import static org.junit.Assert.*;
import org.junit.Test;
import java.util.HashSet;
import java.util.Set;

public class SeekMathTest {
    @Test public void plusTenMovesForward() { assertEquals(70000, SeekMath.jump(60000, 10000, 538029)); }
    @Test public void minusTenMovesBack() { assertEquals(50000, SeekMath.jump(60000, -10000, 538029)); }
    @Test public void minusTenClampsAtZero() { assertEquals(0, SeekMath.jump(4000, -10000, 538029)); assertEquals(0, SeekMath.jump(0, -10000, 538029)); }
    @Test public void plusTenClampsBeforeEnd() { assertEquals(537529, SeekMath.jump(535000, 10000, 538029)); assertEquals(537529, SeekMath.jump(537529, 10000, 538029)); }
    @Test public void unknownDurationOnlyClampsAtZero() { assertEquals(70000, SeekMath.jump(60000, 10000, -1)); assertEquals(0, SeekMath.jump(3000, -10000, -1)); }
    @Test public void tinyVideoNeverNegative() { assertEquals(0, SeekMath.jump(0, 10000, 300)); }
    @Test public void barConversions() {
        assertEquals(0, SeekMath.barFor(0, 538029));
        assertEquals(1000, SeekMath.barFor(538029, 538029));
        assertEquals(1000, SeekMath.barFor(999999, 538029));   // beyond the end
        assertEquals(499, SeekMath.barFor(269014, 538029));   // rounds down
        assertEquals(500, SeekMath.barFor(269015, 538029));
        assertEquals(0, SeekMath.barFor(5000, 0));
        assertEquals(0, SeekMath.posFor(0, 538029));
        assertEquals(538029, SeekMath.posFor(1000, 538029));
        assertEquals(269014, SeekMath.posFor(500, 538029));
        assertEquals(538029, SeekMath.posFor(5000, 538029));   // out of range bar value
        assertEquals(0, SeekMath.posFor(-5, 538029));
        assertEquals(0, SeekMath.posFor(500, -1));
    }
    @Test public void clockText() {
        assertEquals("0:00", SeekMath.clock(0));
        assertEquals("0:09", SeekMath.clock(9999));
        assertEquals("8:58", SeekMath.clock(538029));
        assertEquals("1:01:01", SeekMath.clock(3661000));
        assertEquals("0:00", SeekMath.clock(-5));
    }
    @Test public void nativeFirstUnlessChosenThisSession() {
        String u = "https://www.facebook.com/61585598435912/videos/2402313543548494/";
        Set<String> session = new HashSet<>();
        assertFalse(PlaylistStore.pageModeFor(session, u));       // fresh start: native first, even for a link used in page mode before
        session.add(u);
        assertTrue(PlaylistStore.pageModeFor(session, u));         // user tapped page mode this session
        assertFalse(PlaylistStore.pageModeFor(session, "https://www.facebook.com/x/videos/1/"));
        assertFalse(PlaylistStore.pageModeFor(null, u));
        Set<String> bad = new HashSet<>(); bad.add("https://evil.example/x"); 
        assertFalse(PlaylistStore.pageModeFor(bad, "https://evil.example/x"));   // host check still applies
    }

    @Test public void doubleTapSidesArePhysical() {
        assertEquals(-10000, SeekMath.sideDelta(10, 1080));      // left edge: back
        assertEquals(-10000, SeekMath.sideDelta(539.9f, 1080));  // just left of centre
        assertEquals(10000, SeekMath.sideDelta(540, 1080));      // centre and right: forward
        assertEquals(10000, SeekMath.sideDelta(1070, 1080));
        assertEquals(0, SeekMath.sideDelta(100, 0));             // unknown width: do nothing
        assertEquals(0, SeekMath.sideDelta(100, -5));
    }
    @Test public void clampBarKeepsRange() { assertEquals(0, SeekMath.clampBar(-5)); assertEquals(1000, SeekMath.clampBar(1400)); assertEquals(500, SeekMath.clampBar(500)); }
}
