package com.zaid.fbplaylist;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * In-app update. The app reads a small JSON manifest over https, downloads the APK it names, checks its SHA-256 and that it is
 * the same package, newer, and signed by the same key as the installed app, then hands it to Android's installer.
 * Android always asks the user to confirm the install; nothing here can skip that.
 * Manifest: {"versionCode":48,"versionName":"7.11.0","apkUrl":"https://...","sha256":"64 hex","notes":"optional"}
 */
final class Updater {
    private Updater() { }

    static final int MAX_MANIFEST = 64 * 1024;
    static final long MAX_APK = 120L * 1024 * 1024;
    static final String ACTION_STATUS = "com.zaid.fbplaylist.UPDATE_STATUS";

    static final class Info {
        int versionCode; String versionName, url, sha256, notes;
    }

    interface Progress { void on(long done, long total); }
    interface Fetch { String get(String url) throws Exception; }
    interface Downloader { boolean run(Info i, File dest, Progress p) throws Exception; }
    interface Verifier { String check(Context c, File apk, Info i); }
    interface Installer { void run(Context c, File apk) throws Exception; }
    /** Real network and installer by default; tests replace these to drive the update page without a network or a phone. */
    static volatile Fetch fetch = Updater::readText;
    static volatile Downloader downloader = Updater::download;
    static volatile Verifier verifier = Updater::verifyApk;
    static volatile Installer installer = Updater::install;
    static volatile java.util.function.Predicate<Context> canInstall = Updater::mayInstall;

    static boolean httpsUrl(String u) {
        try {
            java.net.URI x = new java.net.URI(u == null ? "" : u.trim());
            return "https".equals(x.getScheme()) && x.getHost() != null && x.getUserInfo() == null;
        } catch (Exception e) { return false; }
    }

    /** Null when the manifest is not exactly what is expected. */
    static Info parse(String json) {
        try {
            JSONObject o = new JSONObject(json);
            Info i = new Info();
            i.versionCode = o.getInt("versionCode");
            i.versionName = o.optString("versionName", "");
            i.url = o.getString("apkUrl");
            i.sha256 = o.getString("sha256").toLowerCase(Locale.ROOT);
            i.notes = o.optString("notes", "");
            if (i.versionCode <= 0 || !httpsUrl(i.url) || !i.sha256.matches("[0-9a-f]{64}")) return null;
            if (i.versionName.length() > 40) i.versionName = i.versionName.substring(0, 40);
            if (i.notes.length() > 600) i.notes = i.notes.substring(0, 600);
            return i;
        } catch (Exception e) { return null; }
    }

    static boolean newer(Info i, int currentCode) { return i != null && i.versionCode > currentCode; }

    static String readText(String url) throws Exception {
        HttpURLConnection c = open(url);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[4096]; int n;
            while ((n = in.read(b)) > 0) { o.write(b, 0, n); if (o.size() > MAX_MANIFEST) throw new Exception("manifest too large"); }
            return o.toString("UTF-8");
        } finally { c.disconnect(); }
    }

    static HttpURLConnection open(String url) throws Exception {
        if (!httpsUrl(url)) throw new Exception("not https");
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000); c.setReadTimeout(30000);
        c.setInstanceFollowRedirects(true);   // the JDK follows https to https only
        c.setRequestProperty("User-Agent", "fb-playlist-updater");
        if (c.getResponseCode() != 200) throw new Exception("http " + c.getResponseCode());
        return c;
    }

    /** Downloads to dest and returns true only when the SHA-256 equals the manifest's. A wrong file is deleted. */
    static boolean download(Info i, File dest, Progress p) throws Exception {
        HttpURLConnection c = open(i.url);
        try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(dest)) {
            long total = c.getContentLengthLong(), done = 0; byte[] b = new byte[16384]; int n;
            if (total > MAX_APK) throw new Exception("file too large");
            while ((n = in.read(b)) > 0) {
                out.write(b, 0, n); done += n;
                if (done > MAX_APK) throw new Exception("file too large");
                if (p != null) p.on(done, total);
            }
        } finally { c.disconnect(); }
        if (!i.sha256.equals(sha256(dest))) { dest.delete(); return false; }
        return true;
    }

    static String sha256(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(f)) { byte[] b = new byte[16384]; int n; while ((n = in.read(b)) > 0) md.update(b, 0, n); }
        StringBuilder s = new StringBuilder();
        for (byte x : md.digest()) s.append(String.format(Locale.ROOT, "%02x", x));
        return s.toString();
    }

    @SuppressWarnings("deprecation")
    private static Set<String> certs(PackageInfo pi) {
        Set<String> out = new HashSet<>();
        Signature[] sigs = null;
        if (Build.VERSION.SDK_INT >= 28) {
            if (pi.signingInfo != null) sigs = pi.signingInfo.hasMultipleSigners() ? pi.signingInfo.getApkContentsSigners() : pi.signingInfo.getSigningCertificateHistory();
        } else sigs = pi.signatures;
        if (sigs == null) return out;
        try {
            for (Signature s : sigs) {
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                out.add(Arrays.toString(md.digest(s.toByteArray())));
            }
        } catch (Exception ignored) { }
        return out;
    }

    /** Same package, the announced version, newer than the installed one, signed by the installed app's key. Null = fine, else a reason code. */
    @SuppressWarnings("deprecation")
    static String verifyApk(Context ctx, File apk, Info i) {
        try {
            PackageManager pm = ctx.getPackageManager();
            int flags = Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
            PackageInfo n = pm.getPackageArchiveInfo(apk.getAbsolutePath(), flags);
            PackageInfo cur = pm.getPackageInfo(ctx.getPackageName(), flags);
            if (n == null) return "unreadable";
            if (!ctx.getPackageName().equals(n.packageName)) return "package";
            long nv = Build.VERSION.SDK_INT >= 28 ? n.getLongVersionCode() : n.versionCode;
            long cv = Build.VERSION.SDK_INT >= 28 ? cur.getLongVersionCode() : cur.versionCode;
            if (nv != i.versionCode || nv <= cv) return "version";
            Set<String> a = certs(n), b = certs(cur);
            if (a.isEmpty() || b.isEmpty() || !a.equals(b)) return "signature";
            return null;
        } catch (Exception e) { return "error"; }
    }

    /** The open update page listens here so the install prompt is started from the visible activity and every outcome is shown on the page. */
    static volatile java.util.function.Consumer<Intent> statusListener;

    /** The installer's answer goes to our receiver by component: the receiver has no intent filter, so a package-only intent matched nothing and no answer ever came. */
    static Intent statusIntent(Context ctx) { return new Intent(ctx, UpdateReceiver.class).setAction(ACTION_STATUS); }

    static boolean mayInstall(Context ctx) { return Build.VERSION.SDK_INT < 26 || ctx.getPackageManager().canRequestPackageInstalls(); }

    /** Thrown by install() with the stage that failed, so the update page can show where it broke. */
    static final class InstallException extends Exception {
        final String stage;
        InstallException(String stage, Throwable cause) { super(stage + ": " + cause.getClass().getSimpleName() + (cause.getMessage() == null ? "" : " " + cause.getMessage()), cause); this.stage = stage; }
    }

    /** Short detail line for the update page, e.g. "commit: SecurityException". */
    static String detailOf(Exception e) {
        String d = e instanceof InstallException ? ((InstallException) e).stage + ": " + e.getCause().getClass().getSimpleName() : e.getClass().getSimpleName();
        Throwable c = e instanceof InstallException ? e.getCause() : e;
        String m = c.getMessage();
        if (m != null && !m.isEmpty()) d += " " + (m.length() > 90 ? m.substring(0, 90) : m);
        return d.replace('\n', ' ');
    }

    /** Streams the verified APK into a PackageInstaller session. The write stream is closed BEFORE commit (commit refuses a session with an open stream). */
    static void install(Context ctx, File apk) throws Exception {
        String stage = "create";
        PackageInstaller pi = ctx.getPackageManager().getPackageInstaller();
        PackageInstaller.Session s = null;
        int id = -1;
        boolean committed = false;
        try {
            PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            sp.setAppPackageName(ctx.getPackageName());
            sp.setSize(apk.length());
            id = pi.createSession(sp);
            stage = "open";
            s = pi.openSession(id);
            stage = "write";
            try (InputStream in = new FileInputStream(apk); OutputStream out = s.openWrite("app.apk", 0, apk.length())) {
                byte[] b = new byte[16384]; int n;
                while ((n = in.read(b)) > 0) out.write(b, 0, n);
                s.fsync(out);
            }   // stream closed here
            stage = "commit";
            Intent cb = statusIntent(ctx);
            int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            s.commit(PendingIntent.getBroadcast(ctx, id, cb, fl).getIntentSender());
            committed = true;
        } catch (Exception e) {
            if (s != null && !committed) { try { s.abandon(); } catch (Exception ignored) { } }
            else if (s == null && id >= 0) { try { pi.abandonSession(id); } catch (Exception ignored) { } }
            throw new InstallException(stage, e);
        } finally {
            if (s != null) { try { s.close(); } catch (Exception ignored) { } }
        }
    }
}
