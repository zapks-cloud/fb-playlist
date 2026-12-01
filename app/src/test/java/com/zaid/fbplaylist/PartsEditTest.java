package com.zaid.fbplaylist;

import static org.junit.Assert.*;
import org.junit.Test;

public class PartsEditTest {
    static PlaylistStore store(int n) {
        ListsTest.Mem p = new ListsTest.Mem();
        p.m.put("list_json", ListsTest.oldList(n));
        return new PlaylistStore(null, p, "Main");
    }
    static String titles(PlaylistStore s) { StringBuilder b = new StringBuilder(); for (PlaylistStore.Item i : s.items) b.append(i.title.replace("part ", "")); return b.toString(); }

    @Test public void moveAndPersist() {
        ListsTest.Mem p = new ListsTest.Mem(); p.m.put("list_json", ListsTest.oldList(5));
        PlaylistStore s = new PlaylistStore(null, p, "Main");
        assertTrue(s.move(0, 3));
        assertEquals("23415", titles(s));
        assertTrue(s.move(4, 0));
        assertEquals("52341", titles(s));
        assertFalse(s.move(5, 0)); assertFalse(s.move(0, -1));
        PlaylistStore s2 = new PlaylistStore(null, p, "Main");     // order survives a restart
        assertEquals("52341", titles(s2));
    }

    @Test public void currentIndexFollowsTheSameVideoOnMove() {
        for (int n = 1; n <= 5; n++) for (int cur = 0; cur < n; cur++) for (int from = 0; from < n; from++) for (int to = 0; to < n; to++) {
            PlaylistStore s = store(n);
            String want = s.items.get(cur).title;
            int idx = PlaylistStore.idxAfterMove(cur, from, to);
            s.move(from, to);
            assertEquals("n=" + n + " cur=" + cur + " from=" + from + " to=" + to, want, s.items.get(idx).title);
        }
    }

    @Test public void removeKeepsCurrentVideoAndUndoRestoresIt() {
        PlaylistStore s = store(5);
        // remove before, after
        int idx = 2;
        PlaylistStore.Item gone = s.removeAt(0); idx = PlaylistStore.idxAfterRemove(idx, 0);
        assertEquals("part 3", s.items.get(idx).title);
        s.removeAt(4 - 1); // last (part 5)
        assertEquals("part 3", s.items.get(PlaylistStore.idxAfterRemove(idx, 3)).title);
        // undo the first removal
        s.insertAt(0, gone); idx = PlaylistStore.idxAfterInsert(idx, 0);
        assertEquals("part 3", s.items.get(idx).title);
        assertEquals("1234", titles(s));
    }

    @Test public void removingTheCurrentItemPointsAtTheNextOne() {
        PlaylistStore s = store(4);
        s.removeAt(1);
        int idx = PlaylistStore.idxAfterRemove(1, 1);
        assertEquals("part 3", s.items.get(idx).title);       // next in the new order
        s.removeAt(2);                                         // remove the last one while it is current
        idx = PlaylistStore.idxAfterRemove(2, 2);
        assertEquals(s.items.size(), idx);                    // nothing after it: playback stops
        assertNull(s.removeAt(9));
    }

    @Test public void searchMatchesTitleOnly() {
        assertTrue(PlaylistStore.matchesQuery("الجزء 12", "12"));
        assertTrue(PlaylistStore.matchesQuery("Part Twelve", " twelve "));
        assertTrue(PlaylistStore.matchesQuery("anything", "   "));
        assertTrue(PlaylistStore.matchesQuery("anything", null));
        assertFalse(PlaylistStore.matchesQuery("الجزء 1", "99"));
    }

    @Test public void durationIsOnlyUsedForTheSameVideo() {
        PlaylistStore s = store(3);
        String id = s.curId;
        assertEquals(-1, s.durationFor(id), 0);
        s.setResume(1, 252); s.setDuration(1, 750);
        assertEquals(750, s.durationFor(id), 0.01);
        s.setResume(2, 0);                                     // moved to another video: the old length is not valid
        assertEquals(-1, s.durationFor(id), 0);
        s.setDuration(2, 0);                                    // unknown length is ignored
        assertEquals(-1, s.durationFor(id), 0);
    }

    @Test public void finishedFlagAndDeleteCleanup() {
        PlaylistStore s = store(3);
        String id = s.curId;
        assertFalse(s.isFinished(id));
        s.setFinished(id, true); assertTrue(s.isFinished(id));
        PlaylistStore.ListInfo other = s.createList("Other");
        s.deleteList(id);
        assertFalse(s.isFinished(id));
        assertEquals(1, s.lists.size()); assertEquals(other.id, s.lists.get(0).id);
    }

    @Test public void resetAllLeavesOneDefaultList() {
        ListsTest.Mem p = new ListsTest.Mem(); p.m.put("list_json", ListsTest.oldList(4));
        PlaylistStore s = new PlaylistStore(null, p, "Main");
        s.defaultsOverride = ListsTest.oldList(2);
        s.createList("Two"); s.createList("Three");
        s.setResume(3, 99);
        String oldCur = s.curId;
        s.resetAll();
        assertEquals(1, s.lists.size());
        assertEquals("Main", s.lists.get(0).name);
        assertEquals(2, s.items.size());
        assertEquals(0, s.resumeIdx(s.curId)); assertEquals(0f, s.resumePos(s.curId), 0);
        assertNotEquals(oldCur, s.curId);
        PlaylistStore s2 = new PlaylistStore(null, p, "Main");   // survives a restart
        assertEquals(1, s2.lists.size()); assertEquals(2, s2.items.size());
    }
}
