package com.zaid.fbplaylist;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Playlist data: defaults come from assets/playlist.json, user edits live in SharedPreferences. */
final class PlaylistStore {
    static final class Item {
        String id;
        String url;
        String title;
        Item(String id, String url, String title) { this.id = id; this.url = url; this.title = title; }
    }

    private static final Pattern VIDEO = Pattern.compile("facebook\\.com/([0-9A-Za-z.]+)/videos/(?:[^/?#]+/)?(\\d+)");
    private static final Pattern WATCH = Pattern.compile("facebook\\.com/(?:watch/?|video\\.php)\\?(?:[^#]*&)?v=(\\d+)");
    private static final Pattern REEL = Pattern.compile("facebook\\.com/reel/(\\d+)");
    private static final Pattern SHARE = Pattern.compile("facebook\\.com/share/(?:v|r|reel)/([0-9A-Za-z_-]+)");

    private final Context ctx;
    private final SharedPreferences prefs;
    final List<Item> items = new ArrayList<>();

    /** One named list. Its links and resume position live under their own keys, so lists never touch each other. */
    static final class ListInfo {
        final String id; String name;
        ListInfo(String id, String name) { this.id = id; this.name = name; }
    }

    static final int NAME_MAX = 40;
    final List<ListInfo> lists = new ArrayList<>();
    String curId;
    /** True while one shared video plays on its own. Nothing is written to any list or to resume data in this mode. */
    boolean single = false;
    private List<Item> stash;
    private final String defaultName;
    String defaultsOverride;   // tests only: stands in for assets/playlist.json

    PlaylistStore(Context ctx, SharedPreferences prefs, String defaultName) {
        this.ctx = ctx;
        this.prefs = prefs;
        this.defaultName = defaultName;
        load();
    }

    // ---------- named lists ----------

    private String itemsKey(String id) { return "list_json_" + id; }

    private void loadLists() {
        lists.clear();
        String saved = prefs.getString("lists_json", null);
        if (saved != null) {
            try {
                JSONArray a = new JSONArray(saved);
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.getJSONObject(i);
                    String id = o.optString("id", ""), name = o.optString("name", "");
                    if (id.matches("l[0-9]+") && name.length() > 0) lists.add(new ListInfo(id, name));
                }
            } catch (Exception e) { lists.clear(); }
        }
        if (lists.isEmpty()) {
            // First start of a version with lists: the existing single list becomes "l1" and keeps its links, resume and settings.
            // The old keys are left in place as a copy.
            ListInfo first = new ListInfo("l1", defaultName);
            lists.add(first);
            String legacy = prefs.getString("list_json", null);
            SharedPreferences.Editor ed = prefs.edit();
            if (legacy != null) ed.putString(itemsKey("l1"), legacy);
            ed.putInt("li_l1", prefs.getInt("last_idx", 0)).putFloat("lp_l1", prefs.getFloat("last_pos", 0f));
            ed.putInt("list_seq", 1).putString("cur_list", "l1");
            ed.apply();
            saveLists();
        }
        String c = prefs.getString("cur_list", lists.get(0).id);
        curId = null;
        for (ListInfo l : lists) if (l.id.equals(c)) curId = c;
        if (curId == null) curId = lists.get(0).id;
    }

    private void saveLists() {
        try {
            JSONArray a = new JSONArray();
            for (ListInfo l : lists) { JSONObject o = new JSONObject(); o.put("id", l.id); o.put("name", l.name); a.put(o); }
            prefs.edit().putString("lists_json", a.toString()).apply();
        } catch (Exception ignored) { }
    }

    /** Trims, collapses spaces, limits the length. Null when empty. */
    static String cleanName(String n) {
        if (n == null) return null;
        String t = n.replaceAll("\\s+", " ").trim();
        if (t.length() > NAME_MAX) t = t.substring(0, NAME_MAX).trim();
        return t.isEmpty() ? null : t;
    }

    boolean nameTaken(String name, String exceptId) {
        for (ListInfo l : lists) if (!l.id.equals(exceptId) && l.name.equalsIgnoreCase(name)) return true;
        return false;
    }

    /** New empty list, not switched to. Null when the name is empty or already used. */
    ListInfo createList(String rawName) {
        String name = cleanName(rawName);
        if (name == null || nameTaken(name, null)) return null;
        int seq = prefs.getInt("list_seq", lists.size()) + 1;
        ListInfo l = new ListInfo("l" + seq, name);
        lists.add(l);
        prefs.edit().putInt("list_seq", seq).putString(itemsKey(l.id), "[]").putInt("li_" + l.id, 0).putFloat("lp_" + l.id, 0f).apply();
        saveLists();
        return l;
    }

    boolean renameList(String id, String rawName) {
        String name = cleanName(rawName);
        if (name == null || nameTaken(name, id)) return false;
        for (ListInfo l : lists) if (l.id.equals(id)) { l.name = name; saveLists(); return true; }
        return false;
    }

    /** Removes one list and only that list. If it was the last one, an empty list with the default name is made. */
    void deleteList(String id) {
        ListInfo gone = null;
        for (ListInfo l : lists) if (l.id.equals(id)) gone = l;
        if (gone == null) return;
        lists.remove(gone);
        prefs.edit().remove(itemsKey(id)).remove("li_" + id).remove("lp_" + id).remove("ld_" + id).remove("ldi_" + id).remove("lfin_" + id).apply();
        if (lists.isEmpty()) {
            int seq = prefs.getInt("list_seq", 1) + 1;
            ListInfo l = new ListInfo("l" + seq, defaultName);
            lists.add(l);
            prefs.edit().putInt("list_seq", seq).putString(itemsKey(l.id), "[]").apply();
        }
        saveLists();
        if (id.equals(curId)) switchTo(lists.get(0).id);
    }

    /** Replaces the links of this one list with the built-in default parts and puts its resume point at the start. Other lists are not touched. */
    void resetList(String id) {
        boolean ok = false;
        for (ListInfo l : lists) if (l.id.equals(id)) ok = true;
        if (!ok) return;
        String prev = curId;
        curId = id;
        loadDefaults();          // fills and saves under this list's own key
        setResume(0, 0);
        curId = prev;
        loadItems();
    }

    void switchTo(String id) {
        boolean ok = false;
        for (ListInfo l : lists) if (l.id.equals(id)) ok = true;
        if (!ok) return;
        curId = id;
        prefs.edit().putString("cur_list", id).apply();
        loadItems();
    }

    ListInfo current() {
        for (ListInfo l : lists) if (l.id.equals(curId)) return l;
        return lists.get(0);
    }

    int countOf(String id) {
        if (id.equals(curId)) return items.size();
        try { return new JSONArray(prefs.getString(itemsKey(id), "[]")).length(); } catch (Exception e) { return 0; }
    }

    int resumeIdx(String id) { return prefs.getInt("li_" + id, 0); }
    float resumePos(String id) { return prefs.getFloat("lp_" + id, 0f); }
    void setResume(int idx, double pos) { if (single) return; prefs.edit().putInt("li_" + curId, idx).putFloat("lp_" + curId, (float) pos).apply(); }

    /** Only https links on facebook.com, *.facebook.com or fb.watch are accepted. */
    /** Page mode only when the user chose it for this link in this session. Everything else goes native first. */
    static boolean pageModeFor(java.util.Set<String> sessionChoices, String url) {
        return url != null && sessionChoices != null && sessionChoices.contains(url) && validHost(url);
    }

    private static final Pattern YT_ID = Pattern.compile("[A-Za-z0-9_-]{11}");

    /** The 11-character YouTube video id of a youtube.com / youtu.be / shorts / live / embed link, or null. Never trusts anything else in the link. */
    static String youtubeId(String u) {
        if (u == null) return null;
        try {
            java.net.URI x = new java.net.URI(u.trim());
            String host = x.getHost();
            if (host == null || !"https".equals(x.getScheme())) return null;
            host = host.toLowerCase(java.util.Locale.ROOT);
            String path = x.getRawPath() == null ? "" : x.getRawPath();
            String id = null;
            if (host.equals("youtu.be")) {
                String[] seg = path.split("/");
                if (seg.length > 1) id = seg[1];
            } else if (host.equals("youtube.com") || host.endsWith(".youtube.com") || host.equals("youtube-nocookie.com") || host.endsWith(".youtube-nocookie.com")) {
                if (path.equals("/watch") || path.equals("/watch/")) {
                    String q = x.getRawQuery();
                    if (q != null) for (String kv : q.split("&")) if (kv.startsWith("v=")) { id = kv.substring(2); break; }
                } else {
                    Matcher m = Pattern.compile("^/(?:shorts|live|embed|v)/([^/?#]+)").matcher(path);
                    if (m.find()) id = m.group(1);
                }
            }
            return id != null && YT_ID.matcher(id).matches() ? id : null;
        } catch (Exception e) { return null; }
    }

    /** A Facebook link or a YouTube video link. */
    static boolean validLink(String u) { return validHost(u) || youtubeId(u) != null; }

    static boolean validHost(String u) {
        try {
            java.net.URI x = new java.net.URI(u);
            String host = x.getHost();
            if (host == null || !"https".equals(x.getScheme())) return false;
            host = host.toLowerCase(java.util.Locale.ROOT);
            return host.equals("facebook.com") || host.endsWith(".facebook.com") || host.equals("fb.watch");
        } catch (Exception e) { return false; }
    }

    /** Parses the fixed page-state string "ended,paused,time,duration" returned by the app's own script. Null when it is not exactly that. */
    static double[] parsePageState(String val) {
        if (val == null) return null;
        String s = val.replace("\"", "").trim();
        if (s.length() == 0 || s.length() > 80) return null;
        String[] p = s.split(",", -1);
        if (p.length != 4) return null;
        if (!(p[0].equals("0") || p[0].equals("1")) || !(p[1].equals("0") || p[1].equals("1"))) return null;
        try {
            double ct = Double.parseDouble(p[2]), d = Double.parseDouble(p[3]);
            if (Double.isNaN(ct) || Double.isInfinite(ct) || Double.isNaN(d) || Double.isInfinite(d) || ct < 0 || d < 0) return null;
            return new double[]{Double.parseDouble(p[0]), Double.parseDouble(p[1]), ct, d};
        } catch (NumberFormatException e) { return null; }
    }

    /** Rebuilds a safe embed URL from digits/ids only, or null when the link is not a direct video link. */
    static String canonical(String url) {
        Matcher m = VIDEO.matcher(url);
        if (m.find()) return "https://www.facebook.com/" + m.group(1) + "/videos/" + m.group(2) + "/";
        m = REEL.matcher(url);
        if (m.find()) return "https://www.facebook.com/reel/" + m.group(1);
        m = WATCH.matcher(url);
        if (m.find()) return "https://www.facebook.com/watch/?v=" + m.group(1);
        return KnownShares.canonicalFor(url);
    }

    /** Stable key used to drop duplicates. */
    static String keyOf(String url) {
        String yt = youtubeId(url);
        if (yt != null) return "yt:" + yt;
        Matcher m = VIDEO.matcher(url);
        if (m.find()) return m.group(2);
        m = REEL.matcher(url);
        if (m.find()) return m.group(1);
        m = WATCH.matcher(url);
        if (m.find()) return m.group(1);
        m = SHARE.matcher(url);
        if (m.find()) return "share:" + m.group(1);
        String u = url;
        int q = u.indexOf('?'); if (q >= 0) u = u.substring(0, q);
        int h = u.indexOf('#'); if (h >= 0) u = u.substring(0, h);
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        return u.toLowerCase(java.util.Locale.ROOT);
    }

    private void load() {
        loadLists();
        loadItems();
    }

    private void loadItems() {
        items.clear();
        String saved = prefs.getString(itemsKey(curId), null);
        if (saved != null) {
            try { parseInto(new JSONArray(saved)); } catch (Exception e) { items.clear(); }
        } else {
            loadDefaults();
        }
        dedupe();
    }

    void loadDefaults() {
        items.clear();
        if (defaultsOverride != null) {   // tests only
            try { parseInto(new JSONArray(defaultsOverride)); } catch (Exception ignored) { }
        } else try (InputStream in = ctx.getAssets().open("playlist.json")) {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[4096]; int r;
            while ((r = in.read(b)) > 0) bo.write(b, 0, r);
            parseInto(new JSONArray(bo.toString("UTF-8")));
        } catch (Exception ignored) { }
        dedupe();
        save();
    }

    private void parseInto(JSONArray a) throws Exception {
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            String url = o.optString("url", "");
            if (!validLink(url)) continue;
            items.add(new Item(o.optString("id", keyOf(url)), url, o.optString("title", "")));
        }
    }

    void dedupe() {
        List<Item> out = dedupeList(items);
        items.clear();
        items.addAll(out);
    }

    /** Keeps the first item for every video key, preserving order. */
    static List<Item> dedupeList(List<Item> in) {
        Set<String> seen = new HashSet<>();
        List<Item> out = new ArrayList<>();
        for (Item it : in) if (seen.add(keyOf(it.url))) out.add(it);
        return out;
    }

    private static final Pattern URLP = Pattern.compile("https?://[^\\s]+");

    /** Pulls every valid Facebook link out of free text, in order. */
    static List<String> extractLinks(String text) {
        List<String> found = new ArrayList<>();
        Matcher m = URLP.matcher(text == null ? "" : text);
        while (m.find()) {
            String u = m.group().replaceAll("[)\\]\u060C,.]+$", "");
            if (validLink(u)) found.add(u);
        }
        return found;
    }

    /** Next index after the current one, or -1 when playback should stop. repeat: 0 none, 1 list, 2 one. */
    static int nextIndex(int idx, int n, int repeat, boolean manual) {
        if (n <= 0) return -1;
        if (repeat == 2 && !manual) return idx;
        if (idx + 1 < n) return idx + 1;
        return repeat == 1 ? 0 : -1;
    }

    /** Adds links, skipping duplicates. Returns {added, duplicatesIgnored}. */
    int[] addAll(List<String> urls, String titleFmt) {
        Set<String> seen = new HashSet<>();
        for (Item it : items) seen.add(keyOf(it.url));
        int added = 0, dup = 0;
        for (String u : urls) {
            String k = keyOf(u);
            if (!seen.add(k)) { dup++; continue; }
            items.add(new Item(k, u, String.format(titleFmt, items.size() + 1)));
            added++;
        }
        save();
        return new int[]{added, dup};
    }

    /** Replaces a share link with the direct video link once it has been resolved. */
    void setResolved(int index, String canonicalUrl) {
        if (index < 0 || index >= items.size()) return;
        Item it = items.get(index);
        it.url = canonicalUrl;
        it.id = keyOf(canonicalUrl);
        save();
    }

    static final int TITLE_MAX = 80;

    /** Runs an edit on the links of one list (any list, not only the current one) and saves it. */
    private void editList(String id, java.util.function.Consumer<List<Item>> f) {
        if (id.equals(curId)) { f.accept(items); save(); return; }
        boolean ok = false;
        for (ListInfo l : lists) if (l.id.equals(id)) ok = true;
        if (!ok) return;
        String prev = curId;
        curId = id; loadItems();
        f.accept(items); save();
        curId = prev; loadItems();
    }

    /** Copy of one list's links, in order. */
    List<Item> itemsOf(String id) {
        final List<Item> out = new ArrayList<>();
        if (id.equals(curId)) { for (Item it : items) out.add(new Item(it.id, it.url, it.title)); return out; }
        try {
            JSONArray a = new JSONArray(prefs.getString(itemsKey(id), "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                out.add(new Item(o.optString("id", ""), o.optString("url", ""), o.optString("title", "")));
            }
        } catch (Exception ignored) { }
        return out;
    }

    static String cleanTitle(String raw) {
        if (raw == null) return null;
        String t = raw.replaceAll("\\s+", " ").trim();
        if (t.length() > TITLE_MAX) t = t.substring(0, TITLE_MAX).trim();
        return t.isEmpty() ? null : t;
    }

    boolean renameItem(String listId, final int index, String rawTitle) {
        final String t = cleanTitle(rawTitle);
        if (t == null) return false;
        final boolean[] done = {false};
        editList(listId, l -> { if (index >= 0 && index < l.size()) { l.get(index).title = t; done[0] = true; } });
        return done[0];
    }

    static final int URL_OK = 0, URL_BAD = 1, URL_DUP = 2;

    /** Positions in one list of links that are the same video as any of these addresses. */
    /** Plays one link on its own: the real list is set aside in memory, unchanged and still saved as it was. */
    void enterSingle(String url, String title) {
        if (!single) { stash = new ArrayList<>(items); single = true; }
        items.clear();
        items.add(new Item(keyOf(url), url, title));
    }

    /** Puts the real list back. */
    void exitSingle() {
        if (!single) return;
        items.clear();
        items.addAll(stash);
        stash = null; single = false;
    }

    List<Integer> findMatches(String listId, List<String> urls) {
        Set<String> keys = new HashSet<>();
        for (String u : urls) keys.add(keyOf(u));
        List<Integer> out = new ArrayList<>();
        List<Item> its = itemsOf(listId);
        for (int i = 0; i < its.size(); i++) if (keys.contains(keyOf(its.get(i).url))) out.add(i);
        return out;
    }

    /** Replaces the address of one link. The first Facebook link found in the text is used. Refuses invalid hosts and an address another link already has. */
    int editUrl(String listId, final int index, String raw) {
        List<String> found = extractLinks(raw);
        if (found.isEmpty()) return URL_BAD;
        final String u = found.get(0);
        final String k = keyOf(u);
        final int[] res = {URL_BAD};
        editList(listId, l -> {
            if (index < 0 || index >= l.size()) return;
            for (int i = 0; i < l.size(); i++) if (i != index && keyOf(l.get(i).url).equals(k)) { res[0] = URL_DUP; return; }
            l.get(index).url = u; l.get(index).id = k; res[0] = URL_OK;
        });
        return res[0];
    }

    /** Removes one link. The resume point of that list moves with it. */
    void removeItem(String listId, final int index) {
        final boolean[] did = {false};
        editList(listId, l -> { if (index >= 0 && index < l.size()) { l.remove(index); did[0] = true; } });
        if (!did[0]) return;
        int r = prefs.getInt("li_" + listId, 0);
        SharedPreferences.Editor e = prefs.edit();
        if (index < r) e.putInt("li_" + listId, r - 1);
        else if (index == r) e.putFloat("lp_" + listId, 0f);
        e.apply();
    }

    // ---------- parts sheet edits (current list): reorder, remove, undo ----------

    /** Moves one item inside the current list. False when an index is out of range. */
    boolean move(int from, int to) {
        if (from < 0 || to < 0 || from >= items.size() || to >= items.size()) return false;
        if (from == to) return true;
        Item it = items.remove(from);
        items.add(to, it);
        save();
        return true;
    }

    /** Removes one item from the current list and returns it, or null when out of range. */
    Item removeAt(int index) {
        if (index < 0 || index >= items.size()) return null;
        Item it = items.remove(index);
        save();
        return it;
    }

    /** Puts an item back at a position (undo). The position is clamped to the list. */
    void insertAt(int index, Item it) {
        items.add(Math.max(0, Math.min(index, items.size())), it);
        save();
    }

    /** Index of the same video after item "from" moved to "to". */
    static int idxAfterMove(int idx, int from, int to) {
        if (idx == from) return to;
        if (from < idx && to >= idx) return idx - 1;
        if (from > idx && to <= idx) return idx + 1;
        return idx;
    }

    /** Index after the item at "removed" left the list. When the current item itself was removed the index now points at the item that followed it (it can equal the new size). */
    static int idxAfterRemove(int idx, int removed) { return removed < idx ? idx - 1 : idx; }

    /** Index after an item was put back at "at". */
    static int idxAfterInsert(int idx, int at) { return at <= idx ? idx + 1 : idx; }

    /** Search for the parts sheet: case-insensitive substring of the title; blank matches everything. */
    static boolean matchesQuery(String title, String q) {
        if (q == null) return true;
        String t = q.trim();
        if (t.isEmpty()) return true;
        return title != null && title.toLowerCase(java.util.Locale.ROOT).contains(t.toLowerCase(java.util.Locale.ROOT));
    }

    // ---------- resume card detail ----------

    /** Remembers the length (seconds) of the video at idx in the current list, so the home card can show "stopped at X of Y". */
    void setDuration(int idx, double seconds) {
        if (single || !(seconds > 0)) return;
        prefs.edit().putFloat("ld_" + curId, (float) seconds).putInt("ldi_" + curId, idx).apply();
    }

    /** Length in seconds of the video the list resumes at, or -1 when it is not known. */
    double durationFor(String id) {
        if (prefs.getInt("ldi_" + id, -1) != resumeIdx(id)) return -1;
        float d = prefs.getFloat("ld_" + id, -1f);
        return d > 0 ? d : -1;
    }

    void setFinished(String id, boolean on) { if (single) return; prefs.edit().putBoolean("lfin_" + id, on).apply(); }
    boolean isFinished(String id) { return prefs.getBoolean("lfin_" + id, false); }

    /** Danger zone: deletes every list and builds one default list with the built-in parts. */
    void resetAll() {
        SharedPreferences.Editor ed = prefs.edit();
        for (ListInfo l : lists) ed.remove(itemsKey(l.id)).remove("li_" + l.id).remove("lp_" + l.id).remove("ld_" + l.id).remove("ldi_" + l.id).remove("lfin_" + l.id);
        ed.apply();
        lists.clear();
        int seq = prefs.getInt("list_seq", 1) + 1;
        ListInfo l = new ListInfo("l" + seq, defaultName);
        lists.add(l);
        prefs.edit().putInt("list_seq", seq).putString("cur_list", l.id).apply();
        saveLists();
        curId = l.id;
        loadDefaults();
        setResume(0, 0);
    }

    String exportText() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++)
            sb.append(items.get(i).title).append('\n').append(items.get(i).url).append('\n');
        return sb.toString();
    }

    void save() {
        if (single) return;
        try {
            JSONArray a = new JSONArray();
            for (Item it : items) {
                JSONObject o = new JSONObject();
                o.put("id", it.id); o.put("url", it.url); o.put("title", it.title);
                a.put(o);
            }
            prefs.edit().putString(itemsKey(curId), a.toString()).apply();
        } catch (Exception ignored) { }
    }

    /** Shape of a page address for the error details: host and path with digits and long tokens masked, no query, no ids. */
    static String shapeOf(String url) {
        try {
            java.net.URI x = new java.net.URI(url);
            String path = x.getPath() == null ? "" : x.getPath();
            path = path.replaceAll("[0-9]+", "#").replaceAll("[A-Za-z0-9_-]{9,}", "~");
            String q = x.getQuery() == null ? "" : "?" + x.getQuery().replaceAll("=[^&]*", "=").replaceAll("&", "&");
            return x.getHost() + path + q;
        } catch (Exception e) { return "?"; }
    }
}
