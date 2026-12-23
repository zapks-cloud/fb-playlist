package com.zaid.fbplaylist;

import android.app.Dialog;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import static org.junit.Assert.*;
import org.junit.Test;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

/** The normal-data question: it is asked before the app spends data, and a remembered answer skips it. */
@Config(sdk = 34, qualifiers = "ar-w360dp-h740dp-xhdpi", application = android.app.Application.class)
public class ZeroFallbackTest extends ScreenShots {

    static CheckBox findCheck(View v) {
        if (v instanceof CheckBox) return (CheckBox) v;
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) { CheckBox c = findCheck(g.getChildAt(i)); if (c != null) return c; }
        }
        return null;
    }
    Dialog latest() { ShadowLooper.idleMainLooper(); return ShadowDialog.getLatestDialog(); }

    @Test public void rememberedAnswerDecides() {
        assertEquals(0, PlaybackPolicy.fallbackChoice(""));
        assertEquals(0, PlaybackPolicy.fallbackChoice(null));
        assertEquals(1, PlaybackPolicy.fallbackChoice("yes"));
        assertEquals(2, PlaybackPolicy.fallbackChoice("no"));
    }

    @Test public void firstFailureAsksAndTheBoxStartsEmpty() throws Exception {
        MainActivity a = start();
        a.askDataFallback(0, a.token, "boom", 0);
        Dialog d = latest();
        assertNotNull("a question is on screen", d);
        assertTrue(d.isShowing());
        CheckBox c = findCheck(d.getWindow().getDecorView());
        assertNotNull("remember box", c);
        assertFalse("unchecked by default", c.isChecked());
        assertNull("no answer remembered yet", a.prefs.getString("zero_fallback_choice", null));
        assertFalse("nothing played over data yet", a.zeroFallback);
    }

    @Test public void cancelLeavesTheErrorScreenAndSpendsNothing() throws Exception {
        MainActivity a = start();
        a.askDataFallback(0, a.token, "boom", 0);
        Dialog d = latest();
        Button cancel = (Button) findText(d.getWindow().getDecorView(), Button.class, a.getString(R.string.cancel));
        assertNotNull("cancel button", cancel);
        cancel.performClick();
        ShadowLooper.idleMainLooper();
        assertFalse("no data playback", a.zeroFallback);
        assertNotNull("error screen text", a.currentError);
        assertNull("nothing remembered", a.prefs.getString("zero_fallback_choice", null));
    }

    @Test public void rememberNoIsKeptWhenCancelling() throws Exception {
        MainActivity a = start();
        a.askDataFallback(0, a.token, "boom", 0);
        Dialog d = latest();
        findCheck(d.getWindow().getDecorView()).setChecked(true);
        ((Button) findText(d.getWindow().getDecorView(), Button.class, a.getString(R.string.cancel))).performClick();
        ShadowLooper.idleMainLooper();
        assertEquals("no", a.prefs.getString("zero_fallback_choice", ""));
        assertFalse(a.zeroFallback);
    }

    @Test public void rememberedNoSkipsTheQuestion() throws Exception {
        MainActivity a = start();
        a.prefs.edit().putString("zero_fallback_choice", "no").apply();
        int before = ShadowDialog.getShownDialogs().size();
        a.askDataFallback(0, a.token, "boom", 0);
        ShadowLooper.idleMainLooper();
        assertEquals("no new dialog", before, ShadowDialog.getShownDialogs().size());
        assertFalse("no data playback", a.zeroFallback);
        assertNotNull("error screen instead", a.currentError);
    }

    @Test public void rememberedYesSkipsTheQuestion() throws Exception {
        MainActivity a = start();
        a.prefs.edit().putString("zero_fallback_choice", "yes").apply();
        int before = ShadowDialog.getShownDialogs().size();
        a.askDataFallback(0, a.token - 1, "boom", 0);   // a stale part: the decision is taken, no request is made
        ShadowLooper.idleMainLooper();
        assertEquals("no dialog", before, ShadowDialog.getShownDialogs().size());
    }

    @Test public void aNewPartStartsOnTheFreePathAgain() throws Exception {
        MainActivity a = start();
        a.zeroFallback = true;
        a.play("https://www.facebook.com/watch/?v=1", 0, a.token);
        assertFalse("the next part tries the free path first", a.zeroFallback);
    }
}
