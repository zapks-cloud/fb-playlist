package com.zaid.fbplaylist;

import static org.junit.Assert.*;
import org.junit.Test;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class ListsTest {
    /** Minimal in-memory SharedPreferences so the list logic runs on the JVM. */
    static final class Mem implements android.content.SharedPreferences {
        final Map<String, Object> m = new HashMap<>();
        public Map<String, ?> getAll() { return m; }
        public String getString(String k, String d) { return m.containsKey(k) ? (String) m.get(k) : d; }
        public Set<String> getStringSet(String k, Set<String> d) { return d; }
        public int getInt(String k, int d) { return m.containsKey(k) ? (Integer) m.get(k) : d; }
        public long getLong(String k, long d) { return d; }
        public float getFloat(String k, float d) { return m.containsKey(k) ? (Float) m.get(k) : d; }
        public boolean getBoolean(String k, boolean d) { return m.containsKey(k) ? (Boolean) m.get(k) : d; }
        public boolean contains(String k) { return m.containsKey(k); }
        public Editor edit() { return new Ed(); }
        public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) { }
        public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) { }
        final class Ed implements Editor {
            public Editor putString(String k, String v) { m.put(k, v); return this; }
            public Editor putStringSet(String k, Set<String> v) { m.put(k, v); return this; }
            public Editor putInt(String k, int v) { m.put(k, v); return this; }
            public Editor putLong(String k, long v) { m.put(k, v); return this; }
            public Editor putFloat(String k, float v) { m.put(k, v); return this; }
            public Editor putBoolean(String k, boolean v) { m.put(k, v); return this; }
            public Editor remove(String k) { m.remove(k); return this; }
            public Editor clear() { m.clear(); return this; }
            public boolean commit() { return true; }
            public void apply() { }
        }
    }

    static final String L19 = oldList(19);
    static String oldList(int n) {
        StringBuilder b = new StringBuilder("[");
        for (int i = 1; i <= n; i++) {
            if (i > 1) b.append(',');
            b.append("{\"id\":\"v").append(i).append("\",\"url\":\"https://www.facebook.com/p/videos/").append(1000 + i).append("/\",\"title\":\"part ").append(i).append("\"}");
        }
        return b.append("]").toString();
    }

    @Test public void migrationKeepsOldListResumeAndSettings() {
        Mem p = new Mem();
        p.m.put("list_json", L19); p.m.put("last_idx", 6); p.m.put("last_pos", 123.5f);
        p.m.put("dark", false); p.m.put("repeat", 1); p.m.put("q_height", 960);
        PlaylistStore s = new PlaylistStore(null, p, "Main");
        assertEquals(1, s.lists.size());
        assertEquals("Main", s.lists.get(0).name);
        assertEquals(19, s.items.size());
        assertEquals("part 1", s.items.get(0).title);
        assertEquals(6, s.resumeIdx(s.curId));
        assertEquals(123.5f, s.resumePos(s.curId), 0.001f);
        assertEquals(Boolean.FALSE, p.m.get("dark"));   // settings untouched
        assertEquals(1, p.m.get("repeat")); assertEquals(960, p.m.get("q_height"));
        assertEquals(L19, p.m.get("list_json"));        // old copy kept
    }

    @Test public void migrationRunsOnceAndSurvivesRestart() {
        Mem p = new Mem();
        p.m.put("list_json", L19); p.m.put("last_idx", 3);
        new PlaylistStore(null, p, "Main");
        p.m.put("list_json", "[]");   // old key is no longer read after migration
        PlaylistStore s2 = new PlaylistStore(null, p, "Main");
        assertEquals(19, s2.items.size());
        assertEquals(3, s2.resumeIdx(s2.curId));
        assertEquals(1, s2.lists.size());
    }

    @Test public void listsAreIndependent() {
        Mem p = new Mem(); p.m.put("list_json", L19);
        PlaylistStore s = new PlaylistStore(null, p, "Main");
        String main = s.curId;
        PlaylistStore.ListInfo anime = s.createList("  Anime   one ");
        assertNotNull(anime); assertEquals("Anime one", anime.name);
        assertEquals(0, s.countOf(anime.id));
        s.setResume(5, 50);
        s.switchTo(anime.id);
        assertEquals(0, s.items.size());
        s.addAll(java.util.Arrays.asList("https://www.facebook.com/x/videos/777/"), "Part %d");
        assertEquals(1, s.items.size());
        s.setResume(0, 9);
        s.switchTo(main);
        assertEquals(19, s.items.size());                     // main list untouched by the add
        assertEquals(5, s.resumeIdx(main)); assertEquals(50f, s.resumePos(main), 0.001f);
        assertEquals(1, s.countOf(anime.id));
        assertEquals(0, s.resumeIdx(anime.id) + 0);           // anime resume stays its own (idx 0)
        assertEquals(9f, s.resumePos(anime.id), 0.001f);
    }

    @Test public void persistenceAcrossRestartAndCurrentList() {
        Mem p = new Mem(); p.m.put("list_json", L19);
        PlaylistStore s = new PlaylistStore(null, p, "Main");
        PlaylistStore.ListInfo a = s.createList("Anime");
        s.switchTo(a.id);
        s.addAll(java.util.Arrays.asList("https://www.facebook.com/x/videos/777/"), "Part %d");
        PlaylistStore r = new PlaylistStore(null, p, "Main");
        assertEquals(2, r.lists.size());
        assertEquals(a.id, r.curId);
        assertEquals(1, r.items.size());
        r.switchTo("l1");
        assertEquals(19, r.items.size());
    }

    @Test public void namesAreCleanedAndUnique() {
        Mem p = new Mem(); p.m.put("list_json", "[]");
        PlaylistStore s = new PlaylistStore(null, p, "Main");
        assertNull(s.createList("   "));
        assertNull(s.createList(null));
        assertNotNull(s.createList("Anime"));
        assertNull(s.createList("anime"));                    // case-insensitive duplicate
        assertNull(s.createList("MAIN"));                     // equals the default name
        String longName = "x".repeat(80);
        assertEquals(PlaylistStore.NAME_MAX, PlaylistStore.cleanName(longName).length());
        PlaylistStore.ListInfo b = s.createList("Drama");
        assertTrue(s.renameList(b.id, "Drama 2"));
        assertFalse(s.renameList(b.id, "Anime"));
        assertTrue(s.renameList(b.id, "drama 2"));            // renaming to its own name (case change) is allowed
        assertEquals("drama 2", s.lists.get(2).name);
    }

    @Test public void deleteOnlyRemovesThatList() {
        Mem p = new Mem(); p.m.put("list_json", L19);
        PlaylistStore s = new PlaylistStore(null, p, "Main");
        PlaylistStore.ListInfo a = s.createList("Anime");
        s.switchTo(a.id);
        s.addAll(java.util.Arrays.asList("https://www.facebook.com/x/videos/777/"), "Part %d");
        s.deleteList(a.id);
        assertEquals(1, s.lists.size());
        assertEquals("l1", s.curId);                          // falls back to the first list
        assertEquals(19, s.items.size());
        assertNull(p.m.get("list_json_" + a.id));
        s.deleteList("l1");                                   // deleting the last list leaves one empty list, never none
        assertEquals(1, s.lists.size());
        assertEquals(0, s.items.size());
        assertEquals("Main", s.lists.get(0).name);
    }

    @Test public void corruptListIndexFallsBackSafely() {
        Mem p = new Mem(); p.m.put("lists_json", "{broken"); p.m.put("list_json", L19);
        PlaylistStore s = new PlaylistStore(null, p, "Main");
        assertEquals(1, s.lists.size());
        assertEquals(19, s.items.size());
    }

    @Test public void resetReplacesOnlyThatListAndCancelChangesNothing() {
        Mem p = new Mem(); p.m.put("list_json", oldList(3)); p.m.put("last_idx", 2); p.m.put("last_pos", 40f);
        PlaylistStore s = new PlaylistStore(null, p, "Main");
        s.defaultsOverride = oldList(5);
        PlaylistStore.ListInfo a = s.createList("Anime");
        s.switchTo(a.id);
        s.addAll(java.util.Arrays.asList("https://www.facebook.com/x/videos/777/"), "Part %d");
        s.setResume(0, 12);
        s.switchTo("l1");
        // cancel = the app never calls resetList: nothing differs
        assertEquals(3, s.countOf("l1")); assertEquals(1, s.countOf(a.id));
        // reset the non-current list "Anime": Main (current) and its resume stay as they were
        s.resetList(a.id);
        assertEquals("l1", s.curId);
        assertEquals(3, s.items.size());
        assertEquals(2, s.resumeIdx("l1")); assertEquals(40f, s.resumePos("l1"), 0.001f);
        assertEquals(5, s.countOf(a.id));
        assertEquals(0, s.resumeIdx(a.id)); assertEquals(0f, s.resumePos(a.id), 0.001f);
        // reset the current list
        s.resetList("l1");
        assertEquals(5, s.items.size());
        assertEquals(0, s.resumeIdx("l1"));
        assertEquals(5, s.countOf(a.id));
        // unknown id does nothing
        s.resetList("l99");
        assertEquals(5, s.items.size());
    }

    @Test public void linkEditsWorkOnAnyListAndKeepOtherData() {
        Mem p = new Mem();
        p.m.put("list_json", L19); p.m.put("last_idx", 6); p.m.put("last_pos", 50f);
        PlaylistStore s = new PlaylistStore(null, p, "Main");
        String main = s.curId;
        PlaylistStore.ListInfo other = s.createList("Other");
        s.switchTo(other.id);
        s.addAll(java.util.Arrays.asList("https://www.facebook.com/p/videos/2001/", "https://www.facebook.com/p/videos/2002/"), "v %d");
        s.switchTo(main);
        // rename and edit in the NON-current list
        assertTrue(s.renameItem(other.id, 0, "  First   one "));
        assertEquals(PlaylistStore.URL_OK, s.editUrl(other.id, 1, "see https://www.facebook.com/reel/777777/ ok"));
        assertEquals(PlaylistStore.URL_DUP, s.editUrl(other.id, 1, "https://www.facebook.com/p/videos/2001/"));
        assertEquals(PlaylistStore.URL_BAD, s.editUrl(other.id, 1, "https://evil.example/x"));
        java.util.List<PlaylistStore.Item> o = s.itemsOf(other.id);
        assertEquals("First one", o.get(0).title);
        assertEquals("https://www.facebook.com/reel/777777/", o.get(1).url);
        assertEquals(main, s.curId);
        assertEquals(19, s.items.size());          // current list untouched
        // delete before the resume point in the current list moves it
        s.removeItem(main, 2);
        assertEquals(18, s.items.size());
        assertEquals(5, s.resumeIdx(main));
        assertEquals(50f, s.resumePos(main), 0.001f);
        // delete the resume item resets its position only
        s.removeItem(main, 5);
        assertEquals(5, s.resumeIdx(main)); assertEquals(0f, s.resumePos(main), 0.001f);
        assertEquals(17, s.countOf(main));
        // other list data survived
        assertEquals(2, s.countOf(other.id));
        // an existing video is found by any form of its address
        assertEquals(java.util.Arrays.asList(1), s.findMatches(other.id, java.util.Arrays.asList("https://www.facebook.com/reel/777777/?x=1")));
        // survives restart
        PlaylistStore s2 = new PlaylistStore(null, p, "Main");
        assertEquals(17, s2.countOf(main)); assertEquals("First one", s2.itemsOf(other.id).get(0).title);
    }
}
