package com.zaid.fbplaylist;

import android.content.Context;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Measures what a screen open costs on the calling thread and how many picture fetches it starts.
 * Writes a plain report to /tmp/perf-report.txt so the numbers can be quoted as evidence.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "ar-w360dp-h740dp-xhdpi", application = android.app.Application.class)
public class PerfProbe {

    static final StringBuilder R = new StringBuilder();

    static int thumbThreads() {
        int n = 0;
        for (Thread t : Thread.getAllStackTraces().keySet()) if (t.getName().startsWith("thumb")) n++;
        return n;
    }

    static void line(String s) { R.append(s).append('\n'); }

    static void dismissAll() { for (android.app.Dialog d : ShadowDialog.getShownDialogs()) d.dismiss(); ShadowLooper.idleMainLooper(); }

    @Test
    public void measure() throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences("pl", Context.MODE_PRIVATE)
                .edit().putString("scheme", "blue").apply();
        // no saved pictures: every row has to ask for one
        java.io.File dir = new java.io.File(RuntimeEnvironment.getApplication().getFilesDir(), "thumbs");
        if (dir.isDirectory()) for (java.io.File f : dir.listFiles()) f.delete();

        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        ShadowLooper.idleMainLooper(2000, TimeUnit.MILLISECONDS);

        // six lists of ten parts each, the way a real library looks
        for (int l = 0; l < 6; l++) {
            PlaylistStore.ListInfo li = a.store.createList("قائمة رقم " + (l + 1));
            if (li == null) continue;
            a.store.switchTo(li.id);
            java.util.List<String> urls = new java.util.ArrayList<>();
            for (int i = 0; i < 10; i++) urls.add("https://www.facebook.com/watch/?v=" + (9000 + l * 100 + i));
            a.store.addAll(urls, "الجزء %d");
        }
        dismissAll();

        Thumbs.decodes = 0; Thumbs.fetches = 0;
        int before = thumbThreads();
        long t0 = System.nanoTime();
        a.refreshHomeText();
        long homeMs = (System.nanoTime() - t0) / 1_000_000;
        int afterHome = thumbThreads();
        line("HOME rebuild: " + homeMs + " ms on the calling thread, thumb threads " + before + " -> " + afterHome
                + ", picture decodes " + Thumbs.decodes + ", fetches started " + Thumbs.fetches);
        dismissAll();

        Thumbs.decodes = 0; Thumbs.fetches = 0;
        int b2 = thumbThreads();
        t0 = System.nanoTime();
        a.showLists();
        long listsMs = (System.nanoTime() - t0) / 1_000_000;
        int afterLists = thumbThreads();
        line("LISTS page open: " + listsMs + " ms on the calling thread, thumb threads " + b2 + " -> " + afterLists
                + ", picture decodes " + Thumbs.decodes + ", fetches started " + Thumbs.fetches);
        dismissAll();

        Thumbs.decodes = 0; Thumbs.fetches = 0;
        int b3 = thumbThreads();
        PlaylistStore.ListInfo first = a.store.lists.get(0);
        t0 = System.nanoTime();
        a.showManageLinks(first);
        long detailMs = (System.nanoTime() - t0) / 1_000_000;
        line("LIST DETAIL open: " + detailMs + " ms on the calling thread, thumb threads " + b3 + " -> " + thumbThreads()
                + ", picture decodes " + Thumbs.decodes + ", fetches started " + Thumbs.fetches);
        dismissAll();

        // the play path: what starts at the moment a video is opened
        Thumbs.decodes = 0; Thumbs.fetches = 0;
        int b4 = thumbThreads();
        t0 = System.nanoTime();
        try { a.go(0, 0); } catch (Throwable t) { line("go() threw " + t); }
        long goMs = (System.nanoTime() - t0) / 1_000_000;
        line("PLAY open (go): " + goMs + " ms on the calling thread, thumb threads " + b4 + " -> " + thumbThreads()
                + ", fetches started " + Thumbs.fetches);
        try { Thread.sleep(400); } catch (InterruptedException ignored) { }
        line("live thumb threads 400ms after play: " + thumbThreads());

        // a second open of the same screen: separates one-time costs from per-row costs
        dismissAll();
        t0 = System.nanoTime();
        a.showLists();
        line("LISTS page open, second time: " + ((System.nanoTime() - t0) / 1_000_000) + " ms");
        dismissAll();

        // a long list, to see how the list page scales
        PlaylistStore.ListInfo big = a.store.createList("قائمة طويلة");
        if (big != null) {
            a.store.switchTo(big.id);
            java.util.List<String> urls = new java.util.ArrayList<>();
            for (int i = 0; i < 40; i++) urls.add("https://www.facebook.com/watch/?v=" + (70000 + i));
            a.store.addAll(urls, "الجزء %d");
        }
        dismissAll();
        t0 = System.nanoTime();
        a.showManageLinks(big);
        line("LIST DETAIL, 40 parts: " + ((System.nanoTime() - t0) / 1_000_000) + " ms on the calling thread");
        dismissAll();

        try (PrintWriter w = new PrintWriter(new FileOutputStream("/tmp/perf-report.txt"))) { w.print(R.toString()); }
        System.out.println(R);
    }
}
