package com.zaid.fbplaylist;

import static org.junit.Assert.*;
import org.junit.Test;
import java.util.Arrays;

public class ShareIntentTest {
    static final String A = "https://www.facebook.com/watch/?v=111111111111";
    static final String B = "https://www.facebook.com/reel/333333333333";

    @Test public void textWithoutValidLinkGivesNothing() {
        assertTrue(ShareIntent.linksFromText("hello https://example.com/x").isEmpty());
        assertTrue(ShareIntent.linksFromText(null).isEmpty());
    }

    @Test public void linksComeOutInOrder() {
        assertEquals(Arrays.asList(A, B), ShareIntent.linksFromText("a " + A + " b " + B));
    }

    @Test public void singleModeLeavesTheRealListAndItsResumeUntouched() {
        ListsTest.Mem p = new ListsTest.Mem(); p.m.put("list_json", ListsTest.oldList(4));
        PlaylistStore s = new PlaylistStore(null, p, "Main");
        s.setResume(2, 40);
        s.enterSingle(A, "Shared");
        assertTrue(s.single);
        assertEquals(1, s.items.size());
        assertEquals("Shared", s.items.get(0).title);
        // everything a player does while it runs must not reach storage
        s.setResume(0, 99); s.setDuration(0, 500); s.setFinished(s.curId, true); s.save();
        s.addAll(Arrays.asList(B), "x %d");
        PlaylistStore fresh = new PlaylistStore(null, p, "Main");   // what the next app start sees
        assertEquals(4, fresh.items.size());
        assertEquals(2, fresh.resumeIdx(fresh.curId));
        assertEquals(40f, fresh.resumePos(fresh.curId), 0.01f);
        assertFalse(fresh.isFinished(fresh.curId));
        s.exitSingle();
        assertFalse(s.single);
        assertEquals(4, s.items.size());
        assertEquals("part 1", s.items.get(0).title);
    }

    @Test public void secondShareReplacesTheSingleVideoAndStillRestoresTheList() {
        ListsTest.Mem p = new ListsTest.Mem(); p.m.put("list_json", ListsTest.oldList(3));
        PlaylistStore s = new PlaylistStore(null, p, "Main");
        s.enterSingle(A, "one"); s.enterSingle(B, "two");
        assertEquals(1, s.items.size());
        assertEquals("two", s.items.get(0).title);
        s.exitSingle();
        assertEquals(3, s.items.size());
    }
}
