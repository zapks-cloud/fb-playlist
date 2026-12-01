package com.zaid.fbplaylist;

/** Pure decisions behind the auto-next and resume settings (unit-tested). */
final class PlaybackPolicy {
    private PlaybackPolicy() { }
    /** Index to open after a part really ended, or -1 to stop and show the controls. */
    static int afterEnd(boolean autoNext, int idx, int size, int repeat) {
        if (!autoNext) return -1;
        return PlaylistStore.nextIndex(idx, size, repeat, false);
    }
    /** Position (seconds) to start from for a saved position. */
    static double startPos(boolean resume, double saved) { return resume && saved > 0 ? saved : 0; }
}
