package com.zaid.fbplaylist;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Videos received through the Android share sheet. They are standalone: never part of any playlist, kept across app restarts
 * in their own preferences key, newest share first. The first entry is the "last shared video" on the home page.
 * This class does not touch PlaylistStore.
 */
final class SharedVideos {
    static final String KEY = "shared_videos_v1";
    static final int MAX = 50;

    static final class Entry {
        final String url; final String title; boolean failed; double pos;
        Entry(String url, String title, boolean failed) { this.url = url; this.title = title; this.failed = failed; }
    }

    private final SharedPreferences prefs;
    final List<Entry> items = new ArrayList<>();

    SharedVideos(SharedPreferences prefs) {
        this.prefs = prefs;
        try {
            JSONArray a = new JSONArray(prefs.getString(KEY, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                { Entry en = new Entry(o.getString("u"), o.optString("t", ""), o.optBoolean("f", false)); en.pos = o.optDouble("p", 0); items.add(en); }
            }
        } catch (Exception e) { items.clear(); }
    }

    /** Saves every link. The first link of the share ends at the front (the last shared video); a link already saved is moved, not repeated. Returns how many links were new. */
    int addAll(List<String> links, String title) {
        int added = 0;
        for (int i = links.size() - 1; i >= 0; i--) {
            String u = links.get(i);
            Entry old = find(u);
            boolean failed = false; double pos = 0;
            if (old != null) { items.remove(old); failed = old.failed; pos = old.pos; } else added++;
            Entry ne = new Entry(u, title, failed); ne.pos = pos;
            items.add(0, ne);
        }
        while (items.size() > MAX) items.remove(items.size() - 1);
        save();
        return added;
    }

    Entry last() { return items.isEmpty() ? null : items.get(0); }
    int size() { return items.size(); }

    Entry find(String url) { for (Entry e : items) if (e.url.equals(url)) return e; return null; }

    void setFailed(String url, boolean failed) {
        Entry e = find(url);
        if (e == null || e.failed == failed) return;
        e.failed = failed; save();
    }

    /** Stopped-at position in seconds for one saved video (0 = from the start). */
    void setPos(String url, double pos) {
        Entry e = find(url);
        if (e == null || Math.abs(e.pos - pos) < 0.5) return;
        e.pos = Math.max(0, pos); save();
    }

    void remove(String url) {
        Entry e = find(url);
        if (e == null) return;
        items.remove(e); save();
    }

    private void save() {
        JSONArray a = new JSONArray();
        try { for (Entry e : items) a.put(new JSONObject().put("u", e.url).put("t", e.title).put("f", e.failed).put("p", e.pos)); } catch (Exception ignored) { }
        prefs.edit().putString(KEY, a.toString()).apply();
    }
}
