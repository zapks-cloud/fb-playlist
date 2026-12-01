package com.zaid.fbplaylist;

import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.VideoStream;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * YouTube playback without the embedded player: NewPipeExtractor (TeamNewPipe, GPLv3) finds the video and audio streams on the phone
 * and the app's own Media3 player plays them. Result fields are the same ones the Facebook path uses, so Auto/fixed quality work unchanged.
 */
final class YtNative {
    private YtNative() { }

    /** Tests switch this off so the embedded-player path is exercised without a network. */
    static volatile boolean enabled = true;
    private static boolean inited;

    static final class Dl extends Downloader {
        @Override public Response execute(Request r) throws java.io.IOException, ReCaptchaException {
            HttpURLConnection c = (HttpURLConnection) new URL(r.url()).openConnection();
            c.setConnectTimeout(15000); c.setReadTimeout(20000);
            c.setRequestMethod(r.httpMethod());
            c.setInstanceFollowRedirects(true);
            boolean ua = false;
            for (Map.Entry<String, List<String>> e : r.headers().entrySet()) {
                if ("User-Agent".equalsIgnoreCase(e.getKey())) ua = true;
                boolean first = true;
                for (String v : e.getValue()) { if (first) c.setRequestProperty(e.getKey(), v); else c.addRequestProperty(e.getKey(), v); first = false; }
            }
            addSession(r.url(), c);
            if (!ua) c.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0");
            byte[] body = r.dataToSend();
            if (body != null) { c.setDoOutput(true); try (OutputStream o = c.getOutputStream()) { o.write(body); } }
            int code = c.getResponseCode();
            if (code == 429) { c.disconnect(); throw new ReCaptchaException("429", r.url()); }
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            String text = "";
            if (in != null) {
                try (InputStream i = in) {
                    ByteArrayOutputStream bo = new ByteArrayOutputStream(); byte[] b = new byte[16384]; int n;
                    while ((n = i.read(b)) > 0) bo.write(b, 0, n);
                    text = bo.toString("UTF-8");
                }
            }
            Map<String, List<String>> hs = new java.util.HashMap<>();
            for (Map.Entry<String, List<String>> e : c.getHeaderFields().entrySet()) if (e.getKey() != null) hs.put(e.getKey(), e.getValue());
            String last = c.getURL().toString();
            c.disconnect();
            return new Response(code, c.getResponseMessage(), hs, text, last);
        }
    }


    /** The YouTube session of the app's own sign-in (the WebView cookie jar), or "" when not signed in. Read only, never logged. */
    static String sessionCookies() {
        try { String c = android.webkit.CookieManager.getInstance().getCookie("https://www.youtube.com"); return c == null ? "" : c; }
        catch (Throwable t) { return ""; }
    }

    static boolean hasSession() { String c = sessionCookies(); return c.contains("SAPISID="); }

    private static String cookie(String all, String name) {
        for (String part : all.split(";")) { part = part.trim(); if (part.startsWith(name + "=")) return part.substring(name.length() + 1); }
        return null;
    }

    private static String sha1(String s) throws Exception {
        byte[] d = java.security.MessageDigest.getInstance("SHA-1").digest(s.getBytes("UTF-8"));
        StringBuilder b = new StringBuilder(); for (byte x : d) b.append(String.format("%02x", x)); return b.toString();
    }

    /** Authorization header YouTube's web clients expect for a signed-in session (SAPISIDHASH of time, cookie and origin). Null without a session. */
    static String sapisidHash(String all) {
        try {
            long ts = System.currentTimeMillis() / 1000L;
            String origin = "https://www.youtube.com";
            StringBuilder out = new StringBuilder();
            String a = cookie(all, "SAPISID"); String a1 = cookie(all, "__Secure-1PAPISID"); String a3 = cookie(all, "__Secure-3PAPISID");
            if (a == null) a = a3 != null ? a3 : a1;
            if (a == null) return null;
            out.append("SAPISIDHASH ").append(ts).append('_').append(sha1(ts + " " + a + " " + origin));
            if (a1 != null) out.append(" SAPISID1PHASH ").append(ts).append('_').append(sha1(ts + " " + a1 + " " + origin));
            if (a3 != null) out.append(" SAPISID3PHASH ").append(ts).append('_').append(sha1(ts + " " + a3 + " " + origin));
            return out.toString();
        } catch (Throwable t) { return null; }
    }

    /** Adds the signed-in session to requests that go to YouTube itself (never to other hosts), when the user signed in from Settings. */
    private static void addSession(String url, HttpURLConnection c) {
        try {
            String host = new URL(url).getHost();
            if (!(host.equals("www.youtube.com") || host.equals("m.youtube.com") || host.equals("youtube.com"))) return;
            String all = sessionCookies();
            if (!all.contains("SAPISID=") && !all.contains("__Secure-3PAPISID=")) return;
            c.setRequestProperty("Cookie", all);
            String auth = sapisidHash(all);
            if (auth != null) {
                c.setRequestProperty("Authorization", auth);
                c.setRequestProperty("X-Goog-AuthUser", "0");
                c.setRequestProperty("Origin", "https://www.youtube.com");
                c.setRequestProperty("X-Origin", "https://www.youtube.com");
            }
        } catch (Throwable ignored) { }
    }

    /** Client that produced the streams (shown in detail lines) and the User-Agent its stream URLs expect. */
    static volatile String lastClient = "";
    static volatile String playUa;

    private static final String[][] CLIENTS = {
        {"VR", "ANDROID_VR", "1.65.10", "28", "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
         "{\"clientName\":\"ANDROID_VR\",\"clientVersion\":\"1.65.10\",\"deviceMake\":\"Oculus\",\"deviceModel\":\"Quest 3\",\"androidSdkVersion\":32,\"osName\":\"Android\",\"osVersion\":\"12L\",\"hl\":\"en\"}"},
        {"IOS", "IOS", "20.10.4", "5", "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
         "{\"clientName\":\"IOS\",\"clientVersion\":\"20.10.4\",\"deviceMake\":\"Apple\",\"deviceModel\":\"iPhone16,2\",\"osName\":\"iPhone\",\"osVersion\":\"18.3.2.22D82\",\"hl\":\"en\"}"},
        {"AND", "ANDROID", "20.10.38", "3", "com.google.android.youtube/20.10.38 (Linux; U; Android 11) gzip",
         "{\"clientName\":\"ANDROID\",\"clientVersion\":\"20.10.38\",\"androidSdkVersion\":30,\"osName\":\"Android\",\"osVersion\":\"11\",\"hl\":\"en\"}"},
        {"VR2", "ANDROID_VR", "1.60.19", "28", "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 11; eureka-user Build/SQ3A.220605.009.A1) gzip",
         "{\"clientName\":\"ANDROID_VR\",\"clientVersion\":\"1.60.19\",\"deviceMake\":\"Oculus\",\"deviceModel\":\"Quest 3\",\"androidSdkVersion\":30,\"osName\":\"Android\",\"osVersion\":\"11\",\"hl\":\"en\"}"},
        {"IOS2", "IOS", "19.45.4", "5", "com.google.ios.youtube/19.45.4 (iPhone16,2; U; CPU iOS 18_1_0 like Mac OS X;)",
         "{\"clientName\":\"IOS\",\"clientVersion\":\"19.45.4\",\"deviceMake\":\"Apple\",\"deviceModel\":\"iPhone16,2\",\"osName\":\"iPhone\",\"osVersion\":\"18.1.0.22B83\",\"hl\":\"en\"}"},
    };

    private static String post(String ua, String cname, String cver, String visitor, String body) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL("https://www.youtube.com/youtubei/v1/player?prettyPrint=false").openConnection();
        c.setConnectTimeout(12000); c.setReadTimeout(15000);
        c.setRequestMethod("POST"); c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json");
        c.setRequestProperty("User-Agent", ua);
        c.setRequestProperty("X-YouTube-Client-Name", cname);
        c.setRequestProperty("X-YouTube-Client-Version", cver);
        if (visitor != null) c.setRequestProperty("X-Goog-Visitor-Id", visitor);
        try (OutputStream o = c.getOutputStream()) { o.write(body.getBytes("UTF-8")); }
        int code = c.getResponseCode();
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        if (in == null) throw new java.io.IOException("http " + code);
        ByteArrayOutputStream bo = new ByteArrayOutputStream(); byte[] b = new byte[16384]; int n;
        try (InputStream i = in) { while ((n = i.read(b)) > 0) bo.write(b, 0, n); }
        c.disconnect();
        return bo.toString("UTF-8");
    }

    /** One YouTube app identity (ANDROID_VR, IOS, ANDROID): their stream URLs come back ready to play, without a signature. Returns null and appends the reason when refused. */
    private static FbResolver.Result viaClient(String id, String[] cl, StringBuilder why) {
        String visitor = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                String ctx = cl[5];
                if (visitor != null) ctx = ctx.substring(0, ctx.length() - 1) + ",\"visitorData\":\"" + visitor + "\"}";
                String body = "{\"context\":{\"client\":" + ctx + "},\"videoId\":\"" + id + "\",\"contentCheckOk\":true,\"racyCheckOk\":true}";
                org.json.JSONObject d = new org.json.JSONObject(post(cl[4], cl[3], cl[2], visitor, body));
                org.json.JSONObject ps = d.optJSONObject("playabilityStatus");
                String st = ps == null ? "?" : ps.optString("status", "?");
                org.json.JSONObject sd = d.optJSONObject("streamingData");
                if (!"OK".equals(st) || sd == null) {
                    if (attempt == 0 && "LOGIN_REQUIRED".equals(st)) {
                        org.json.JSONObject rc = d.optJSONObject("responseContext");
                        String vd = rc == null ? "" : rc.optString("visitorData", "");
                        if (!vd.isEmpty()) { visitor = vd; continue; }
                    }
                    why.append(cl[0]).append(':').append(st).append(' ');
                    return null;
                }
                FbResolver.Result r = parse(id, d, sd);
                if (r == null) { why.append(cl[0]).append(":nostreams "); return null; }
                lastClient = cl[0]; playUa = cl[4];
                return r;
            } catch (Throwable t) { why.append(cl[0]).append(':').append(t.getClass().getSimpleName()).append(' '); return null; }
        }
        return null;
    }

    private static long num(org.json.JSONObject o, String k) { return o == null ? -1 : o.optLong(k, -1); }

    static FbResolver.Result parse(String id, org.json.JSONObject d, org.json.JSONObject sd) throws Exception {
        FbResolver.Result r = new FbResolver.Result();
        r.videoId = id;
        org.json.JSONObject vdt = d.optJSONObject("videoDetails");
        if (vdt != null) r.durationMs = vdt.optLong("lengthSeconds", 0) * 1000L;
        org.json.JSONArray af = sd.optJSONArray("adaptiveFormats");
        if (af == null) return null;
        java.util.Map<Integer, org.json.JSONObject> byH = new java.util.TreeMap<>();
        org.json.JSONObject bestA = null;
        for (int i = 0; i < af.length(); i++) {
            org.json.JSONObject f = af.getJSONObject(i);
            String url = f.optString("url", ""); String mt = f.optString("mimeType", "");
            if (url.isEmpty()) continue;
            if (mt.startsWith("video/mp4") && mt.contains("avc1")) {
                int h = f.optInt("height", 0);
                if (h <= 0 || h > 1080) continue;
                org.json.JSONObject o = byH.get(h);
                if (o == null || f.optInt("bitrate") > o.optInt("bitrate")) byH.put(h, f);
            } else if (mt.startsWith("audio/mp4") && mt.contains("mp4a")) {
                org.json.JSONObject at = f.optJSONObject("audioTrack");
                if (at != null && !at.optBoolean("audioIsDefault", true)) continue;
                if (bestA == null || f.optInt("bitrate") > bestA.optInt("bitrate")) bestA = f;
            }
        }
        java.util.List<Integer> hs = new ArrayList<>(byH.keySet());
        java.util.Collections.reverse(hs);
        for (int h : hs) {
            org.json.JSONObject f = byH.get(h);
            String mt = f.optString("mimeType", "");
            int w = f.optInt("width", 0); if (w <= 0) w = h * 16 / 9;
            FbResolver.Rendition q = new FbResolver.Rendition(w, h, Math.max(f.optInt("bitrate", h * 2500), 1), codecIn(mt), f.getString("url"));
            org.json.JSONObject ir = f.optJSONObject("initRange"), xr = f.optJSONObject("indexRange");
            q.initEnd = num(ir, "end") ; q.indexStart = num(xr, "start"); q.indexEnd = num(xr, "end");
            if (ir != null) q.initEnd = Long.parseLong(ir.optString("end", "-1"));
            if (xr != null) { q.indexStart = Long.parseLong(xr.optString("start", "-1")); q.indexEnd = Long.parseLong(xr.optString("end", "-1")); }
            r.video.add(q);
        }
        if (bestA != null) {
            r.audioUrl = bestA.getString("url"); r.audioBw = Math.max(bestA.optInt("bitrate", 128000), 1); r.audioCodecs = codecIn(bestA.optString("mimeType", ""));
            org.json.JSONObject ir = bestA.optJSONObject("initRange"), xr = bestA.optJSONObject("indexRange");
            if (ir != null) r.audioInitEnd = Long.parseLong(ir.optString("end", "-1"));
            if (xr != null) { r.audioIndexStart = Long.parseLong(xr.optString("start", "-1")); r.audioIndexEnd = Long.parseLong(xr.optString("end", "-1")); }
        }
        return r.usable() ? r : null;
    }

    private static String codecIn(String mime) {
        int i = mime.indexOf("codecs=\"");
        if (i < 0) return "avc1.4d401f";
        String c = mime.substring(i + 8); int e = c.indexOf('"');
        return e < 0 ? c : c.substring(0, e);
    }

    /** Tries the YouTube app identities one by one, then NewPipeExtractor. The exception text says what each one answered. */
    static FbResolver.Result resolveAll(String id) throws Exception {
        StringBuilder why = new StringBuilder();
        final boolean session = hasSession();
        why.append("session:").append(session ? "used " : "none ");
        if (session) {   // signed in from Settings: let NewPipeExtractor (web client) use that session first
            try { FbResolver.Result r = resolve(id); lastClient = "NP+session"; playUa = null; return r; }
            catch (Throwable t) { why.append("NPs:").append(t.getClass().getSimpleName()).append(' '); }
        }
        for (String[] cl : CLIENTS) { FbResolver.Result r = viaClient(id, cl, why); if (r != null) return r; }
        if (!session) {
            try { FbResolver.Result r = resolve(id); lastClient = "NP"; playUa = null; return r; }
            catch (Throwable t) { why.append("NP:").append(t.getClass().getSimpleName()); }
        }
        throw new Exception(why.toString().trim());
    }

    /** Blocking (network): call off the main thread. Throws with the extractor's own exception name when YouTube refuses. */
    static FbResolver.Result resolve(String id) throws Exception {
        synchronized (YtNative.class) { if (!inited) { NewPipe.init(new Dl()); inited = true; } }
        StreamInfo si = StreamInfo.getInfo("https://www.youtube.com/watch?v=" + id);
        FbResolver.Result r = new FbResolver.Result();
        r.videoId = id;
        r.durationMs = si.getDuration() * 1000L;
        List<VideoStream> vs = new ArrayList<>();
        for (VideoStream v : si.getVideoOnlyStreams()) {
            String codec = v.getCodec() == null ? "" : v.getCodec();
            if (v.getContent() == null || !v.isUrl() || v.getHeight() <= 0 || v.getHeight() > 1080 || !codec.startsWith("avc1")) continue;
            vs.add(v);
        }
        vs.sort((a, b) -> b.getHeight() != a.getHeight() ? b.getHeight() - a.getHeight() : b.getBitrate() - a.getBitrate());
        int lastH = -1;
        for (VideoStream v : vs) {
            if (v.getHeight() == lastH) continue;
            lastH = v.getHeight();
            int w = v.getWidth() > 0 ? v.getWidth() : v.getHeight() * 16 / 9;
            int bw = v.getBitrate() > 0 ? v.getBitrate() : v.getHeight() * 2500;
            FbResolver.Rendition q = new FbResolver.Rendition(w, v.getHeight(), bw, codecOf(codec(v)), v.getContent());
            q.initEnd = v.getInitEnd(); q.indexStart = v.getIndexStart(); q.indexEnd = v.getIndexEnd();
            r.video.add(q);
        }
        AudioStream best = null;
        for (AudioStream a : si.getAudioStreams()) {
            String codec = a.getCodec() == null ? "" : a.getCodec();
            if (a.getContent() == null || !a.isUrl() || !codec.startsWith("mp4a")) continue;
            if (best == null || a.getAverageBitrate() > best.getAverageBitrate()) best = a;
        }
        if (best != null) {
            r.audioUrl = best.getContent(); r.audioBw = Math.max(best.getAverageBitrate() * 1000, 1); r.audioCodecs = codecOf(best.getCodec());
            r.audioInitEnd = best.getInitEnd(); r.audioIndexStart = best.getIndexStart(); r.audioIndexEnd = best.getIndexEnd();
        }
        if (!r.usable()) throw new Exception("no mp4 streams (" + si.getVideoOnlyStreams().size() + " video, " + si.getAudioStreams().size() + " audio)");
        return r;
    }

    private static String codec(VideoStream v) { return v.getCodec(); }
    private static String codecOf(String c) { return c == null || !c.matches("[A-Za-z0-9.]+") ? "avc1.4d401f" : c; }
}
