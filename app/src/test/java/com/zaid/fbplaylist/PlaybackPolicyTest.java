package com.zaid.fbplaylist;

import static org.junit.Assert.*;
import org.junit.Test;

public class PlaybackPolicyTest {
    @Test public void autoNextOnAdvancesAtEnd() { assertEquals(3, PlaybackPolicy.afterEnd(true, 2, 5, 0)); }
    @Test public void autoNextOffStopsAtEnd() { assertEquals(-1, PlaybackPolicy.afterEnd(false, 2, 5, 0)); assertEquals(-1, PlaybackPolicy.afterEnd(false, 2, 5, 1)); }
    @Test public void autoNextOnLastPartStopsWithoutRepeat() { assertEquals(-1, PlaybackPolicy.afterEnd(true, 4, 5, 0)); }
    @Test public void autoNextOnLastPartWrapsWithRepeatList() { assertEquals(0, PlaybackPolicy.afterEnd(true, 4, 5, 1)); }
    @Test public void resumeOnKeepsSavedPosition() { assertEquals(95.5, PlaybackPolicy.startPos(true, 95.5), 0.0); }
    @Test public void resumeOffStartsAtZero() { assertEquals(0, PlaybackPolicy.startPos(false, 95.5), 0.0); }
    @Test public void resumeOnWithNothingSavedIsZero() { assertEquals(0, PlaybackPolicy.startPos(true, 0), 0.0); assertEquals(0, PlaybackPolicy.startPos(true, -3), 0.0); }
    @Test public void togglingOffThenOnRestoresSavedPosition() {
        double saved = 42; assertEquals(0, PlaybackPolicy.startPos(false, saved), 0.0); assertEquals(42, PlaybackPolicy.startPos(true, saved), 0.0);
    }
}
