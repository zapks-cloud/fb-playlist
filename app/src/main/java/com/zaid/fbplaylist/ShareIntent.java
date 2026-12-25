package com.zaid.fbplaylist;

import android.content.Intent;

import java.util.ArrayList;
import java.util.List;

/** Reads Facebook links out of an Android share (ACTION_SEND, text/plain). A shared video plays on its own and is never added to a list. */
final class ShareIntent {
    private ShareIntent() { }

    /** Set on the intent once it was handled, so a recreate (theme change, restore) does not run the share again. */
    static final String EXTRA_HANDLED = "com.zaid.fbplaylist.SHARE_HANDLED";

    /** True for a share we have not handled yet. */
    static boolean isFreshShare(Intent intent) {
        return intent != null && Intent.ACTION_SEND.equals(intent.getAction())
                && !intent.getBooleanExtra(EXTRA_HANDLED, false);
    }

    /** Valid Facebook links in the shared text, in order. Empty when there are none. Links are passed on as they are. */
    static List<String> linksFrom(Intent intent) {
        if (intent == null) return new ArrayList<>();
        return linksFromText(intent.getCharSequenceExtra(Intent.EXTRA_TEXT));
    }

    static List<String> linksFromText(CharSequence text) {
        return PlaylistStore.extractLinks(text == null ? "" : text.toString());
    }
}
