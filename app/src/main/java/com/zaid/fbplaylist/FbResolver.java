package com.zaid.fbplaylist;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

/**
 * Finds the media files of one public Facebook video from its page, on the phone, with no login and no cookies.
 * It reads the JSON data blocks in the page (never runs page scripts), keeps only media whose video_id equals the
 * expected id, and accepts only https links on Facebook's own CDN hosts. The signed links expire, so nothing is saved.
 */
final class FbResolver {
    static final int LOGIN = 1, NONE = 2, NETWORK = 3;
    private static final int MAX_BYTES = 6 * 1024 * 1024;
    private static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/151.0.0.0 Safari/537.36";
    /** The Facebook Lite app identity: with it Facebook answers the public page instead of a login wall. */
    static final String UA_LITE = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/122.0.0.0 Mobile Safari/537.36"
        + " [FBAN/FBLITE;FBAV/401.0.0.0.79;FBBV/123456789;FBDM/{density=2.75,width=1080,height=2340};FBLC/ar_AR;FBRV/0;FBCR/;FBMF/samsung;FBBD/samsung;"
        + "FBPN/com.facebook.lite;FBDV/SM-A505F;FBSV/10;FBOP/1;FBCA/armeabi-v7a:armeabi;]";
    /** Set from the user's setting: ask Facebook as the Lite app, and play from the Lite video front. */
    static volatile boolean lite;

    static final class Failure extends Exception {
        final int kind;
        Failure(int kind, String m) { super(m); this.kind = kind; }
    }

    static final class Rendition {
        final int w, h, bandwidth; final String codecs; String url;
        long initEnd = -1, indexStart = -1, indexEnd = -1;   // byte ranges of the file's header and segment index (from the page)
        Rendition(int w, int h, int bandwidth, String codecs, String url) { this.w = w; this.h = h; this.bandwidth = bandwidth; this.codecs = codecs; this.url = url; }
        boolean hasRanges() { return initEnd > 0 && indexStart == initEnd + 1 && indexEnd > indexStart; }
        /** Real pixel size, width x height, as delivered (portrait videos are taller than wide). Isolated so RTL text keeps the order. */
        String label() { return "\u2066" + w + "\u00D7" + h + "\u2069"; }   // left-to-right isolate so Arabic text cannot reverse it: width x height
    }

    static final class Result {
        String videoId;
        final List<Rendition> video = new ArrayList<>();   // sorted high to low
        String audioUrl; int audioBw = -1; String audioCodecs = "mp4a.40.2";
        long audioInitEnd = -1, audioIndexStart = -1, audioIndexEnd = -1;
        long durationMs = -1;
        String muxedHd, muxedSd;
        boolean zeroRated;   // the media addresses carry the Lite video front
        /** True when a real adaptive (DASH) manifest can be built: duration, byte ranges for every video track and for the audio. */
        boolean dashOk() {
            if (durationMs <= 0 || audioUrl == null || !(audioInitEnd > 0 && audioIndexStart == audioInitEnd + 1 && audioIndexEnd > audioIndexStart)) return false;
            int n = 0;
            for (Rendition q : video) if (q.hasRanges()) n++;
            return n > 0;
        }
        boolean usable() { return (!video.isEmpty() && audioUrl != null) || muxedHd != null || muxedSd != null; }
    }

    /**
     * The zero-rated front the Facebook Lite app uses for video: the same CDN host under a "z-m-" name, which the
     * carrier counts inside the free Facebook offer. Only the host changes; scheme, path and the signed query stay.
     */
    static String zeroRatedUrl(String u) {
        try {
            java.net.URI x = new java.net.URI(u);
            String host = x.getHost();
            if (host == null) return u;
            String h = host.toLowerCase(Locale.ROOT);
            if (!h.endsWith(".fbcdn.net")) return u;
            String nh = h.startsWith("z-m-") ? h : "z-m-" + h;
            if (nh.equals(h)) return u;
            return new java.net.URI(x.getScheme(), x.getUserInfo(), nh, x.getPort(), x.getPath(), x.getQuery(), x.getFragment()).toString();
        } catch (Exception e) { return u; }
    }

    /** The same address with the Lite front removed, so playback can fall back to normal data. */
    static String plainUrl(String u) {
        try {
            java.net.URI x = new java.net.URI(u);
            String host = x.getHost();
            if (host == null) return u;
            String h = host.toLowerCase(Locale.ROOT);
            if (!h.startsWith("z-m-")) return u;
            return new java.net.URI(x.getScheme(), x.getUserInfo(), h.substring(4), x.getPort(), x.getPath(), x.getQuery(), x.getFragment()).toString();
        } catch (Exception e) { return u; }
    }

    /** Puts every media address of a result on the Lite front, or takes it off again. Safe to call twice. */
    static void applyZeroRate(Result r, boolean on) {
        if (r == null) return;
        for (Rendition q : r.video) q.url = on ? zeroRatedUrl(q.url) : plainUrl(q.url);
        if (r.audioUrl != null) r.audioUrl = on ? zeroRatedUrl(r.audioUrl) : plainUrl(r.audioUrl);
        if (r.muxedHd != null) r.muxedHd = on ? zeroRatedUrl(r.muxedHd) : plainUrl(r.muxedHd);
        if (r.muxedSd != null) r.muxedSd = on ? zeroRatedUrl(r.muxedSd) : plainUrl(r.muxedSd);
        r.zeroRated = on;
    }

    /** https and a Facebook CDN or Facebook host only, no user info. */
    static boolean validMedia(String u) {
        try {
            URI x = new URI(u);
            String host = x.getHost();
            if (host == null || !"https".equals(x.getScheme()) || x.getUserInfo() != null) return false;
            host = host.toLowerCase(Locale.ROOT);
            return host.equals("fbcdn.net") || host.endsWith(".fbcdn.net") || host.equals("facebook.com") || host.endsWith(".facebook.com");
        } catch (Exception e) { return false; }
    }

    static String idOf(String pageUrl) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("/videos/(?:[^/?#]+/)?(\\d+)").matcher(pageUrl);
        if (m.find()) return m.group(1);
        m = java.util.regex.Pattern.compile("/reel/(\\d+)").matcher(pageUrl);
        if (m.find()) return m.group(1);
        m = java.util.regex.Pattern.compile("/(?:watch/?|video\\.php)\\?(?:[^#]*&)?v=(\\d+)").matcher(pageUrl);
        return m.find() ? m.group(1) : null;
    }

    /**
     * Address to request for a canonical video address. Facebook answers a plain client with HTTP 400 on /reel/<id>, but the
     * watch address redirects (HTTP 302) to the video's /<page>/videos/<id>/ page, which serves the data the parser reads.
     * Same route yt-dlp's reel extractor takes. Every redirect is still checked for https and a Facebook host.
     */
    static String fetchUrlFor(String canonicalUrl) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^https://www\\.facebook\\.com/reel/(\\d+)/?$").matcher(canonicalUrl);
        return m.find() ? "https://www.facebook.com/watch/?v=" + m.group(1) + "&_rdr" : canonicalUrl;
    }

    /** Single combined file: the HD file, or the SD file when asked for (after the HD file failed) or when it is the only one. */
    static String pickMuxed(Result r, boolean sd) {
        if (r == null) return null;
        if (sd && r.muxedSd != null) return r.muxedSd;
        return r.muxedHd != null ? r.muxedHd : r.muxedSd;
    }

    /** True when the single-file mode failed on the HD file and a different SD file is left to try. */
    static boolean canFallBackToSd(Result r, int mode, boolean sdTried) {
        return r != null && mode == 2 && !sdTried && r.muxedHd != null && r.muxedSd != null && !r.muxedHd.equals(r.muxedSd);
    }

    /** Page load for a canonical address, with the reel route above. A reel page must hold this id as a Video attachment of its post. */
    static Result load(String canonicalUrl) throws Failure {
        String id = idOf(canonicalUrl);
        String html = fetch(fetchUrlFor(canonicalUrl));
        if (!fetchUrlFor(canonicalUrl).equals(canonicalUrl) && !postHasVideoAttachment(html, id)) throw new Failure(NONE, "page does not hold this video");
        return parse(html, id);
    }

    /**
     * The post-to-video relation used by yt-dlp's Facebook extractor: the page's JSON has an "attachments" list whose
     * "media" node is a Video with exactly this id. A video that is merely mentioned elsewhere on the page does not count.
     */
    static boolean postHasVideoAttachment(String html, String videoId) {
        if (html == null || videoId == null) return false;
        int from = 0;
        while (true) {
            int a = html.indexOf("data-sjs>", from);
            if (a < 0) return false;
            a += 9;
            int e = html.indexOf("</script>", a);
            if (e < 0) return false;
            from = e;
            String block = html.substring(a, e);
            if (!block.contains("attachments") || !block.contains(videoId)) continue;
            try { if (attachmentMedia(new JSONObject(block), videoId, false)) return true; } catch (Exception ignored) { }
        }
    }

    private static boolean attachmentMedia(Object o, String id, boolean inAttachments) {
        if (o instanceof JSONObject) {
            JSONObject j = (JSONObject) o;
            if (inAttachments) {
                JSONObject m = j.optJSONObject("media");
                if (m != null && id.equals(m.optString("id")) && "Video".equals(m.optString("__typename"))) return true;
            }
            java.util.Iterator<String> it = j.keys();
            while (it.hasNext()) {
                String k = it.next(); Object v = j.opt(k);
                if (v instanceof JSONObject || v instanceof JSONArray) if (attachmentMedia(v, id, inAttachments || k.equals("attachments"))) return true;
            }
        } else if (o instanceof JSONArray) {
            JSONArray a = (JSONArray) o;
            for (int i = 0; i < a.length(); i++) { Object v = a.opt(i); if (v instanceof JSONObject || v instanceof JSONArray) if (attachmentMedia(v, id, inAttachments)) return true; }
        }
        return false;
    }

    /** One page request, up to 4 redirects, each checked for https and a Facebook host. A login or checkpoint page stops here. */
    static String fetch(String pageUrl) throws Failure {
        String cur = pageUrl;
        for (int hop = 0; hop < 5; hop++) {
            if (!PlaylistStore.validHost(cur)) throw new Failure(NONE, "bad host");
            try {
                URL u = new URL(cur);
                String path = u.getPath() == null ? "" : u.getPath();
                if (path.startsWith("/login") || path.startsWith("/checkpoint")) throw new Failure(LOGIN, "login page");
                HttpURLConnection c = (HttpURLConnection) u.openConnection();
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(15000); c.setReadTimeout(20000);
                c.setRequestProperty("User-Agent", lite ? UA_LITE : UA);
                c.setRequestProperty("Accept", "text/html,application/xhtml+xml");
                c.setRequestProperty("Accept-Language", "en-US,en;q=0.8");
                c.setRequestProperty("Accept-Encoding", "gzip");
                int code = c.getResponseCode();
                if (code >= 300 && code < 400) {
                    String loc = c.getHeaderField("Location");
                    c.disconnect();
                    if (loc == null) throw new Failure(NETWORK, "redirect without target");
                    cur = new URL(u, loc).toString();
                    continue;
                }
                if (code != 200) { c.disconnect(); throw new Failure(NETWORK, "http " + code); }
                InputStream in = c.getInputStream();
                if ("gzip".equalsIgnoreCase(c.getContentEncoding())) in = new GZIPInputStream(in);
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                byte[] b = new byte[16384]; int n;
                while ((n = in.read(b)) > 0) { o.write(b, 0, n); if (o.size() > MAX_BYTES) break; }
                in.close(); c.disconnect();
                return o.toString("UTF-8");
            } catch (Failure f) { throw f;
            } catch (Exception e) { throw new Failure(NETWORK, String.valueOf(e.getMessage())); }
        }
        throw new Failure(NETWORK, "too many redirects");
    }

    /** Reads the page's JSON data blocks. Throws NONE when no media for expectedId was found. */
    static Result parse(String html, String expectedId) throws Failure {
        if (html == null || expectedId == null) throw new Failure(NONE, "no input");
        Result r = new Result();
        int from = 0;
        while (true) {
            int a = html.indexOf("data-sjs>", from);
            if (a < 0) break;
            a += 9;
            int e = html.indexOf("</script>", a);
            if (e < 0) break;
            from = e;
            String block = html.substring(a, e);
            if (!block.contains("representations") && !block.contains("browser_native_")) continue;
            try {
                Object root = new JSONObject(block);
                boolean mine = block.contains("\"" + expectedId + "\"");
                walk(root, r, expectedId, mine);
            } catch (Exception ignored) { }
        }
        if (r.video.isEmpty() && r.muxedHd == null && r.muxedSd == null) progressiveFallback(html, expectedId, r);
        if (r.video.isEmpty() && r.muxedHd == null && r.muxedSd == null) throw new Failure(NONE, "no media for this video");
        r.videoId = expectedId;
        r.video.sort((x, y) -> y.h != x.h ? Integer.compare(y.h, x.h) : Integer.compare(y.bandwidth, x.bandwidth));
        return r;
    }

    private static void walk(Object o, Result r, String id, boolean mine) {
        if (o instanceof JSONObject) {
            JSONObject j = (JSONObject) o;
            if (j.has("representations") && id.equals(j.optString("video_id"))) addReps(j.optJSONArray("representations"), r);
            if (id.equals(j.optString("id")) && j.optLong("playable_duration_in_ms", -1) > 0 && r.durationMs <= 0) r.durationMs = j.optLong("playable_duration_in_ms");
            if (mine) {
                String hd = j.optString("browser_native_hd_url", ""), sd = j.optString("browser_native_sd_url", "");
                if (r.muxedHd == null && hd.length() > 0 && validMedia(hd)) r.muxedHd = hd;
                if (r.muxedSd == null && sd.length() > 0 && validMedia(sd)) r.muxedSd = sd;
                // The plain single-file fields the page also carries (the names the Facebook Lite-era pages use). Same CDN check.
                if (r.muxedHd == null) r.muxedHd = firstMedia(j, "hd_src", "playable_url_quality_hd");
                if (r.muxedSd == null) r.muxedSd = firstMedia(j, "sd_src", "playable_url");
            }
            java.util.Iterator<String> it = j.keys();
            while (it.hasNext()) { Object v = j.opt(it.next()); if (v instanceof JSONObject || v instanceof JSONArray) walk(v, r, id, mine); }
        } else if (o instanceof JSONArray) {
            JSONArray a = (JSONArray) o;
            for (int i = 0; i < a.length(); i++) { Object v = a.opt(i); if (v instanceof JSONObject || v instanceof JSONArray) walk(v, r, id, mine); }
        }
    }

    /** A direct file address held in one of the page's plain fields, or null when the field is empty or not a Facebook media link. */
    private static String firstMedia(JSONObject j, String... keys) {
        for (String k : keys) {
            String v = j.optString(k, "");
            if (v.length() > 0 && validMedia(v)) return v;
        }
        return null;
    }

    /**
     * Last resort when no JSON block named a file: the first quoted progressive MP4 address on Facebook's CDN anywhere in
     * the page. Only used when the page itself carries the expected video id, so a page for another video is still refused.
     */
    private static void progressiveFallback(String html, String expectedId, Result r) {
        if (expectedId == null || !html.contains("\"" + expectedId + "\"")) return;
        int from = 0;
        while (true) {
            int a = html.indexOf("https", from);
            if (a < 0) return;
            from = a + 5;
            int e = html.indexOf('"', a);
            if (e < 0 || e - a > 1200) continue;
            String u = html.substring(a, e).replace("\\/", "/");
            if (u.indexOf(".mp4") < 0 || !validMedia(u)) continue;
            if (r.muxedHd == null) { r.muxedHd = u; return; }
        }
    }

    private static void addReps(JSONArray reps, Result r) {
        if (reps == null) return;
        for (int i = 0; i < reps.length(); i++) {
            JSONObject x = reps.optJSONObject(i);
            if (x == null) continue;
            String url = x.optString("base_url", ""), mime = x.optString("mime_type", "");
            if (!validMedia(url)) continue;
            int bw = x.optInt("bandwidth", 0);
            if (mime.startsWith("video/")) {
                int w = x.optInt("width", 0), h = x.optInt("height", 0);
                if (w <= 0 || h <= 0) continue;
                boolean dup = false;
                for (Rendition q : r.video) if (q.h == h && q.w == w && q.bandwidth == bw) dup = true;
                if (!dup) {
                    Rendition nr = new Rendition(w, h, bw, x.optString("codecs", ""), url);
                    long[] rg = ranges(x.optJSONArray("segments"));
                    if (rg != null) { nr.initEnd = rg[0]; nr.indexStart = rg[1]; nr.indexEnd = rg[2]; }
                    r.video.add(nr);
                }
            } else if (mime.startsWith("audio/")) {
                if (bw > r.audioBw) {
                    r.audioBw = bw; r.audioUrl = url;
                    String ac = x.optString("codecs", "");
                    if (ac.matches("[A-Za-z0-9.]+")) r.audioCodecs = ac;
                    long[] rg = ranges(x.optJSONArray("segments"));
                    if (rg != null) { r.audioInitEnd = rg[0]; r.audioIndexStart = rg[1]; r.audioIndexEnd = rg[2]; } else { r.audioInitEnd = r.audioIndexStart = r.audioIndexEnd = -1; }
                }
            }
        }
    }

    /** The page lists byte ranges per file: [0..a] header, [a+1..b] segment index. Returns {a, a+1, b} or null. */
    private static long[] ranges(JSONArray segs) {
        if (segs == null || segs.length() < 2) return null;
        JSONObject a = segs.optJSONObject(0), b = segs.optJSONObject(1);
        if (a == null || b == null) return null;
        long as = a.optLong("start", -1), ae = a.optLong("end", -1), bs = b.optLong("start", -1), be = b.optLong("end", -1);
        if (as != 0 || ae <= 0 || bs != ae + 1 || be <= bs) return null;
        return new long[]{ae, bs, be};
    }

    private static String esc(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;"); }

    /**
     * Builds an on-demand DASH manifest from the files and byte ranges found on the page, so the player can switch
     * quality by itself. The text is made here from validated numbers and https links; nothing from the page runs.
     */
    static String buildMpd(Result r) {
        StringBuilder b = new StringBuilder();
        double sec = r.durationMs / 1000.0;
        b.append("<?xml version=\"1.0\"?><MPD xmlns=\"urn:mpeg:dash:schema:mpd:2011\" type=\"static\" profiles=\"urn:mpeg:dash:profile:isoff-on-demand:2011\" minBufferTime=\"PT2S\" mediaPresentationDuration=\"PT")
         .append(String.format(Locale.US, "%.3f", sec)).append("S\"><Period>");
        b.append("<AdaptationSet id=\"1\" mimeType=\"video/mp4\" segmentAlignment=\"true\" subsegmentAlignment=\"true\" subsegmentStartsWithSAP=\"1\">");
        int n = 0;
        for (Rendition q : r.video) {
            if (!q.hasRanges() || !q.codecs.matches("[A-Za-z0-9.]+")) continue;
            b.append("<Representation id=\"v").append(n++).append("\" bandwidth=\"").append(q.bandwidth).append("\" width=\"").append(q.w)
             .append("\" height=\"").append(q.h).append("\" codecs=\"").append(q.codecs).append("\"><BaseURL>").append(esc(q.url))
             .append("</BaseURL><SegmentBase indexRange=\"").append(q.indexStart).append('-').append(q.indexEnd).append("\"><Initialization range=\"0-")
             .append(q.initEnd).append("\"/></SegmentBase></Representation>");
        }
        b.append("</AdaptationSet><AdaptationSet id=\"2\" mimeType=\"audio/mp4\" segmentAlignment=\"true\" subsegmentAlignment=\"true\" subsegmentStartsWithSAP=\"1\"><Representation id=\"a0\" bandwidth=\"")
         .append(Math.max(r.audioBw, 1)).append("\" codecs=\"").append(r.audioCodecs).append("\"><BaseURL>").append(esc(r.audioUrl))
         .append("</BaseURL><SegmentBase indexRange=\"").append(r.audioIndexStart).append('-').append(r.audioIndexEnd).append("\"><Initialization range=\"0-")
         .append(r.audioInitEnd).append("\"/></SegmentBase></Representation></AdaptationSet></Period></MPD>");
        return b.toString();
    }

    /** Picks the rendition for a saved height: the largest not above it, otherwise the lowest. Null saved height = highest. */
    static Rendition choose(Result r, int savedHeight) {
        if (r.video.isEmpty()) return null;
        if (savedHeight <= 0) return r.video.get(0);
        Rendition best = null;
        for (Rendition q : r.video) if (q.h <= savedHeight && (best == null || q.h > best.h)) best = q;
        return best != null ? best : r.video.get(r.video.size() - 1);
    }
}
