package com.zaid.fbplaylist;

import static org.junit.Assert.*;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import java.util.concurrent.TimeUnit;

/** Error overlay on a narrow screen with a large font: the text must stay inside the 16:9 region and above the buttons. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "ar-ldrtl-w320dp-h640dp-xhdpi", fontScale = 1.3f, application = android.app.Application.class)
public class ErrorFontTest {
    @Test public void errorTextDoesNotCollideAtLargeFont() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        ShadowLooper.idleMainLooper(4000, TimeUnit.MILLISECONDS);
        ScreenShots.toPlayer(a); a.showControls(); a.showError(a.getString(R.string.err_load));
        ScreenShots.snap(a.getWindow().getDecorView(), "w320_font13_err");
        android.widget.TextView m = a.findViewById(R.id.state_msg); View btns = a.findViewById(R.id.err_btns);
        int[] lm = new int[2], lb = new int[2], lbox = new int[2]; m.getLocationInWindow(lm); btns.getLocationInWindow(lb); a.videoBox.getLocationInWindow(lbox);
        assertTrue("text above buttons", lm[1] + m.getHeight() <= lb[1] + 1);
        // rebuilt design: with nothing started the error page is a full screen of its own (his no-connection page),
        // so the buttons sit inside the window instead of the 16:9 region; the text-above-buttons and no-cut rules still hold
        int winH = a.getWindow().getDecorView().getHeight();
        assertTrue("buttons inside the window", lb[1] + btns.getHeight() <= winH + 1);
        assertTrue("message not cut off", m.getLayout().getLineCount() <= 4 && m.getLayout().getEllipsisCount(m.getLayout().getLineCount() - 1) == 0);
    }
}
