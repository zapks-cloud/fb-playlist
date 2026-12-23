package com.zaid.fbplaylist;

import android.app.Dialog;
import android.widget.CheckBox;
import static org.junit.Assert.*;
import org.junit.Test;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;

/** Renders the normal-data question as the user sees it, in Arabic and in English. */
@Config(sdk = 34, qualifiers = "ar-w360dp-h740dp-xhdpi", application = android.app.Application.class)
public class ZeroFallbackShots extends ScreenShots {
    @Test public void askArabic() throws Exception {
        new java.io.File("/tmp/shots").mkdirs();
        MainActivity a = start();
        a.askDataFallback(0, a.token, "boom", 0);
        snapDialog("zero_ask_ar");
        assertNotNull(ZeroFallbackTest.findCheck(ShadowDialog.getLatestDialog().getWindow().getDecorView()));
    }

    @Test @Config(sdk = 34, qualifiers = "en-w360dp-h740dp-xhdpi", application = android.app.Application.class)
    public void askEnglish() throws Exception {
        new java.io.File("/tmp/shots").mkdirs();
        MainActivity a = start();
        a.askDataFallback(0, a.token, "boom", 0);
        snapDialog("zero_ask_en");
        Dialog d = ShadowDialog.getLatestDialog();
        assertNotNull(ZeroFallbackTest.findCheck(d.getWindow().getDecorView()));
    }

    @Test public void settingsSubtitleNoLongerPromisesFree() throws Exception {
        new java.io.File("/tmp/shots").mkdirs();
        MainActivity a = start();
        String sub = a.getString(R.string.zero_rate_sub);
        assertFalse("no promise that the data is counted free", sub.contains("فالبيانات") || sub.contains("counts inside"));
        a.showSettings();
        snapDialog("zero_settings_ar");
    }
}
