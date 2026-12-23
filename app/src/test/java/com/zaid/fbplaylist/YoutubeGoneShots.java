package com.zaid.fbplaylist;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

import java.util.concurrent.TimeUnit;

/** The screen an older playlist entry gets when its link is a YouTube one: a plain message, Home and Next still usable. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "ar-ldrtl-w360dp-h780dp-xhdpi", application = android.app.Application.class)
public class YoutubeGoneShots {
    @Test public void youtubeEntryRefused() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        ShadowLooper.idleMainLooper(4000, TimeUnit.MILLISECONDS);
        ScreenShots.toPlayer(a);
        a.showControls();
        a.showError(a.getString(R.string.err_yt_gone), MainActivity.ERR_INVALID);
        ScreenShots.snap(a.getWindow().getDecorView(), "w360_err_youtube_gone");
    }
}
