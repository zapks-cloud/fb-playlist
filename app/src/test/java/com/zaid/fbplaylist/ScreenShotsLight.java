package com.zaid.fbplaylist;

import org.robolectric.Robolectric;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

@Config(sdk = 34, qualifiers = "ar-w360dp-h740dp-xhdpi", application = android.app.Application.class)
public class ScreenShotsLight extends ScreenShots {
    { pre = "light_"; }
    @Override MainActivity start() throws Exception {
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        c.getSharedPreferences("pl", android.content.Context.MODE_PRIVATE).edit().putBoolean("dark", false).commit();
        return super.start();
    }
}
