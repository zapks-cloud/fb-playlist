package com.zaid.fbplaylist;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One small picture per video, read from the same public page the player already reads and kept as a file on the phone.
 * The file name is the video's stable key, so nothing is written into the playlist data and a missing picture is simply
 * fetched again. Every failure is silent: the row keeps its placeholder, and a failed attempt is not retried for hours.
 */
final class Thumbs {
    private Thumbs() { }

    private static final Pattern OG = Pattern.compile("<meta[^>]+property=\"og:image\"[^>]+content=\"([^\"]+)\"", Pattern.CASE_INSENSITIVE);
    private static final Pattern OG_ALT = Pattern.compile("<meta[^>]+content=\"([^\"]+)\"[^>]+property=\"og:image\"", Pattern.CASE_INSENSITIVE);
    private static final String UA = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/151.0 Mobile Safari/537.36";
    private static final int MAX_BYTES = 3 * 1024 * 1024;
    private static final long RETRY_AFTER_MS = 6 * 3600_000L;

    private static final Set<String> inFlight = Collections.synchronizedSet(new HashSet<String>());
    static int decodes, fetches;   // measurement counters, read by the performance probe
    // Every row asks for a picture; doing that work on the row's own thread is what froze the lists page and
    // competed with playback. One queue for the network, one for decoding, both shared by every row.
    private static final java.util.concurrent.ExecutorService NET = java.util.concurrent.Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "thumb-net"); t.setPriority(Thread.MIN_PRIORITY); return t; });
    private static final java.util.concurrent.ExecutorService DECODE = java.util.concurrent.Executors.newSingleThreadExecutor(r -> new Thread(r, "thumb-decode"));
    private static final android.util.LruCache<String, Bitmap> MEM = new android.util.LruCache<String, Bitmap>(8 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    private static Handler main;   // created on first use, so the parsing helpers work without an Android runtime
    private static Handler main() { if (main == null) main = new Handler(Looper.getMainLooper()); return main; }

    static String safe(String key) { return key == null || key.isEmpty() ? "x" : key.replaceAll("[^A-Za-z0-9_-]", "_"); }

    /** The saved picture for one video key (the file itself is the record that it was fetched). */
    static File fileFor(Context c, String key) {
        File d = new File(c.getFilesDir(), "thumbs");
        if (!d.exists()) d.mkdirs();
        return new File(d, safe(key) + ".jpg");
    }

    /** Decodes a saved picture near the size a row shows it, or null when there is none. */
    static Bitmap read(File f, int w, int h) {
        if (f == null || !f.isFile() || f.length() == 0) return null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getPath(), o);
            if (o.outWidth <= 0 || o.outHeight <= 0) return null;
            int s = 1;
            while (o.outWidth / (s * 2) >= w && o.outHeight / (s * 2) >= h) s *= 2;
            o.inJustDecodeBounds = false; o.inSampleSize = s;
            return BitmapFactory.decodeFile(f.getPath(), o);
        } catch (Throwable t) { return null; }
    }

    /** Puts the saved picture in a row image, or leaves the placeholder when there is none yet. Never reads the disk here. */
    static void show(final Context c, final ImageView v, final String key) {
        if (v == null || key == null) return;
        Bitmap hit = MEM.get(key);
        if (hit != null) { v.setImageBitmap(hit); return; }
        if (v.getTag() == null) v.setTag(key);
        final Context app = c.getApplicationContext();
        DECODE.execute(() -> {
            Bitmap b = MEM.get(key);
            if (b == null) {
                decodes++;
                Bitmap raw = read(fileFor(app, key), 160, 96);
                if (raw == null) return;
                b = round(raw, 10 * app.getResources().getDisplayMetrics().density);
                MEM.put(key, b);
            }
            final Bitmap out = b;
            main().post(() -> { if (key.equals(String.valueOf(v.getTag()))) v.setImageBitmap(out); });
        });
    }

    /** The corners are cut into the picture itself, so the row looks the same on every Android version. */
    static Bitmap round(Bitmap src, float radius) {
        if (src == null) return null;
        try {
            Bitmap out = Bitmap.createBitmap(src.getWidth(), src.getHeight(), Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setShader(new BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
            c.drawRoundRect(new RectF(0, 0, src.getWidth(), src.getHeight()), radius, radius, p);
            return out;
        } catch (Throwable t) { return src; }
    }

    /** Fetches a missing picture in the background and hands it to the row that asked for it. Never blocks a list. */
    static void ensure(final Context c, final SharedPreferences prefs, final String pageUrl, final String key, final ImageView v) {
        if (key == null || pageUrl == null) return;
        final File f = fileFor(c, key);
        if (f.isFile() && f.length() > 0) { show(c, v, key); return; }
        if (prefs != null && System.currentTimeMillis() - prefs.getLong("thumb_try_" + safe(key), 0) < RETRY_AFTER_MS) return;
        if (!inFlight.add(key)) return;
        final Context app = c.getApplicationContext();
        fetches++;
        NET.execute(() -> {
            boolean ok = false;
            try { ok = fetch(app, pageUrl, key); } catch (Throwable ignored) { }
            inFlight.remove(key);
            if (!ok) { if (prefs != null) prefs.edit().putLong("thumb_try_" + safe(key), System.currentTimeMillis()).apply(); return; }
            MEM.remove(key);
            if (v == null) return;
            main().post(() -> { if (key.equals(String.valueOf(v.getTag()))) show(c, v, key); });
        });
    }

    /** Reads the page once, takes its picture address, downloads the picture and saves it under the key. */
    static boolean fetch(Context c, String pageUrl, String key) {
        String canonical = PlaylistStore.canonical(pageUrl);
        String page = canonical != null ? canonical : pageUrl;
        String html;
        try { html = FbResolver.fetch(FbResolver.fetchUrlFor(page)); } catch (FbResolver.Failure f) { return false; } catch (Throwable t) { return false; }
        String u = thumbUrl(html);
        if (u == null) return false;
        byte[] b = download(u);
        if (b == null || b.length == 0) return false;
        File f = fileFor(c, key);
        File tmp = new File(f.getPath() + ".part");
        try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(b); } catch (Throwable t) { return false; }
        return tmp.renameTo(f) || f.isFile();
    }

    /** The page's own picture address: the og:image tag first, then the thumbnail objects the page data carries. */
    static String thumbUrl(String html) {
        if (html == null) return null;
        Matcher m = OG.matcher(html);
        if (m.find()) { String u = unesc(m.group(1)); if (FbResolver.validMedia(u)) return u; }
        m = OG_ALT.matcher(html);
        if (m.find()) { String u = unesc(m.group(1)); if (FbResolver.validMedia(u)) return u; }
        int i = html.indexOf("preferred_thumbnail");
        if (i < 0) i = html.indexOf("\"thumbnailImage\"");
        if (i < 0) i = html.indexOf("\"thumbnail\"");
        if (i < 0) return null;
        int j = html.indexOf("\"uri\":\"", i);
        if (j < 0 || j - i > 4000) return null;
        int e = html.indexOf('"', j + 7);
        if (e <= j) return null;
        String u = unesc(html.substring(j + 7, e));
        return FbResolver.validMedia(u) ? u : null;
    }

    private static String unesc(String s) { return s.replace("\\/", "/").replace("&amp;", "&"); }

    /** One https picture on Facebook's CDN, up to a few megabytes. */
    private static byte[] download(String u) {
        HttpURLConnection c = null;
        try {
            URL url = new URL(u);
            if (!"https".equals(url.getProtocol())) return null;
            c = (HttpURLConnection) url.openConnection();
            c.setConnectTimeout(12000); c.setReadTimeout(15000);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Referer", "https://www.facebook.com/");
            if (c.getResponseCode() != 200) return null;
            String ct = c.getContentType();
            if (ct != null && !ct.toLowerCase(java.util.Locale.ROOT).startsWith("image/")) return null;
            try (InputStream in = c.getInputStream(); ByteArrayOutputStream o = new ByteArrayOutputStream()) {
                byte[] b = new byte[16384]; int n;
                while ((n = in.read(b)) > 0) { o.write(b, 0, n); if (o.size() > MAX_BYTES) return null; }
                return o.toByteArray();
            }
        } catch (Throwable t) { return null; } finally { if (c != null) c.disconnect(); }
    }
}
