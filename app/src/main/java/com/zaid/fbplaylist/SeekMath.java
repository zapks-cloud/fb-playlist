package com.zaid.fbplaylist;

import java.util.Locale;

/** Pure helpers for the progress bar and the plus/minus 10 second buttons. */
final class SeekMath {
    static final int BAR_MAX = 1000;

    /** Position after a jump of deltaMs, kept inside the video. Unknown duration (<= 0) only clamps at 0. */
    static long jump(long posMs, long deltaMs, long durMs) {
        long t = posMs + deltaMs;
        if (durMs > 0) t = Math.min(t, Math.max(0, durMs - 500));   // stop just before the end so the end event fires normally
        return Math.max(0, t);
    }

    /** Bar progress 0..BAR_MAX for a position. */
    static int barFor(long posMs, long durMs) {
        if (durMs <= 0) return 0;
        long p = Math.max(0, Math.min(posMs, durMs));
        return (int) (BAR_MAX * p / durMs);
    }

    /** Position for a bar value 0..BAR_MAX. */
    static long posFor(int bar, long durMs) {
        if (durMs <= 0) return 0;
        int b = Math.max(0, Math.min(bar, BAR_MAX));
        return durMs * b / BAR_MAX;
    }

    static int clampBar(int bar) { return Math.max(0, Math.min(bar, BAR_MAX)); }

    static String clock(long ms) {
        long t = Math.max(0, ms) / 1000;
        return t >= 3600 ? String.format(Locale.US, "%d:%02d:%02d", t / 3600, (t / 60) % 60, t % 60)
                         : String.format(Locale.US, "%d:%02d", t / 60, t % 60);
    }

    static final long STEP_MS = 10000;

    /** Double-tap on the physical left half jumps back, right half forward. Raw screen side, so Arabic (right-to-left) layout does not flip it. 0 when the width is unknown. */
    static long sideDelta(float x, float width) {
        if (width <= 0) return 0;
        return x < width / 2f ? -STEP_MS : STEP_MS;
    }
}
