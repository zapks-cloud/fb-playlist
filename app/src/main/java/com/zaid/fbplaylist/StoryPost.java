package com.zaid.fbplaylist;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

/**
 * Finds the video of a Facebook post page (story.php?story_fbid=..&id=..) from the page's own JSON data.
 * Same relation as yt-dlp: the post node lists "attachments", whose "media" node is a Video with an id. A Video id counts
 * only when it sits inside a node that carries this post's id. Videos elsewhere on the page (recommended, related) are
 * ignored. Zero or several different matching ids is a failure. The story id is never used as a video id.
 */
final class StoryPost {
    private StoryPost() { }

    static final class Outcome {
        String videoId;      // null when not found
        String diag = "";    // counts only: no ids, tokens or page text
    }

    private static final String[] ID_KEYS = {"post_id", "story_fbid", "top_level_post_id", "legacy_story_id", "id"};

    private static final class Ctx {
        String storyId;
        int blocks, withAtt, videoNodes;
        final Set<String> all = new HashSet<>();
        final Set<String> matched = new HashSet<>();
        int postNodes;
    }

    static Outcome find(String html, String storyId) {
        Outcome out = new Outcome();
        Ctx c = new Ctx();
        c.storyId = storyId;
        if (html == null || storyId == null || !storyId.matches("[0-9]{5,30}")) { out.diag = "no input"; return out; }
        int from = 0;
        while (true) {
            int a = html.indexOf("<script", from);
            if (a < 0) break;
            int gt = html.indexOf('>', a);
            int e = gt < 0 ? -1 : html.indexOf("</script>", gt);
            if (gt < 0 || e < 0) break;
            from = e;
            String block = html.substring(gt + 1, e).trim();
            if (block.length() < 2 || block.length() > 4_000_000) continue;
            c.blocks++;
            if (!block.contains("attachments")) continue;
            Object root = parse(block, 0);
            if (root == null) continue;
            c.withAtt++;
            walk(root, false, false, c, 0);
        }
        out.diag = "blocks=" + c.blocks + " att=" + c.withAtt + " vid=" + c.videoNodes + " ids=" + c.all.size() + " post=" + c.postNodes + " match=" + c.matched.size();
        if (c.matched.size() == 1) out.videoId = c.matched.iterator().next();
        return out;
    }

    /** A JSON object/array, or a JSON string literal that holds one (escaped JSON). */
    private static Object parse(String s, int depth) {
        try {
            if (s.startsWith("{")) return new JSONObject(s);
            if (s.startsWith("[")) return new JSONArray(s);
            if (s.startsWith("\"") && depth < 2) {
                String inner = new JSONArray("[" + s + "]").getString(0).trim();
                return parse(inner, depth + 1);
            }
        } catch (Exception ignored) { }
        return null;
    }

    private static boolean hasStoryId(JSONObject j, String storyId) {
        for (String k : ID_KEYS) {
            Object v = j.opt(k);
            if (v instanceof String && storyId.equals(v)) return true;
            if (v instanceof Number && storyId.equals(String.valueOf(((Number) v).longValue()))) return true;
        }
        return false;
    }

    private static void walk(Object o, boolean inAtt, boolean inPost, Ctx c, int depth) {
        if (depth > 60) return;
        if (o instanceof JSONObject) {
            JSONObject j = (JSONObject) o;
            boolean post = inPost;
            if (!post && hasStoryId(j, c.storyId)) { post = true; c.postNodes++; }
            if (inAtt) {
                JSONObject m = j.optJSONObject("media");
                if (m != null && "Video".equals(m.optString("__typename"))) {
                    String id = m.optString("id");
                    if (id.matches("[0-9]{5,30}") && !id.equals(c.storyId)) {
                        c.videoNodes++;
                        c.all.add(id);
                        if (post) c.matched.add(id);
                    }
                }
            }
            Iterator<String> it = j.keys();
            while (it.hasNext()) {
                String k = it.next();
                Object v = j.opt(k);
                if (v instanceof String) {
                    String sv = ((String) v).trim();
                    if (sv.length() > 20 && (sv.startsWith("{") || sv.startsWith("[")) && sv.contains("attachments")) {
                        Object inner = parse(sv, 1);
                        if (inner != null) walk(inner, inAtt || k.equals("attachments"), post, c, depth + 1);
                    }
                } else if (v instanceof JSONObject || v instanceof JSONArray) {
                    walk(v, inAtt || k.equals("attachments"), post, c, depth + 1);
                }
            }
        } else if (o instanceof JSONArray) {
            JSONArray a = (JSONArray) o;
            for (int i = 0; i < a.length(); i++) {
                Object v = a.opt(i);
                if (v instanceof JSONObject || v instanceof JSONArray) walk(v, inAtt, inPost, c, depth + 1);
            }
        }
    }

    /** story.php address on a Facebook host: returns {storyFbid, pageId} (digits only) or null. */
    static String[] idsOf(String url) {
        try {
            java.net.URI u = new java.net.URI(url);
            String h = u.getHost() == null ? "" : u.getHost().toLowerCase(java.util.Locale.ROOT);
            if (!(h.equals("facebook.com") || h.endsWith(".facebook.com"))) return null;
            if (!"/story.php".equals(u.getPath())) {
                // group post page: /groups/<group>/permalink/<post>/ or /groups/<group>/posts/<post>/ (the post id is the story id; the group id is not a page id)
                java.util.regex.Matcher g = java.util.regex.Pattern.compile("^/groups/[0-9A-Za-z.]+/(?:permalink|posts)/([0-9]{5,30})/?$").matcher(u.getPath() == null ? "" : u.getPath());
                return g.find() ? new String[]{g.group(1), null} : null;
            }
            String q = u.getRawQuery() == null ? "" : u.getRawQuery();
            String sid = null, pid = null;
            for (String kv : q.split("&")) {
                if (kv.startsWith("story_fbid=")) sid = kv.substring(11);
                else if (kv.startsWith("id=")) pid = kv.substring(3);
            }
            if (sid == null || !sid.matches("[0-9]{5,30}")) return null;
            return new String[]{sid, pid != null && pid.matches("[0-9]{5,30}") ? pid : null};
        } catch (Exception e) { return null; }
    }

    /** Address played for a found video: the page's own videos address when the page id is known. */
    static String canonicalFor(String pageId, String videoId) {
        return pageId != null ? "https://www.facebook.com/" + pageId + "/videos/" + videoId + "/" : "https://www.facebook.com/watch/?v=" + videoId;
    }
}
