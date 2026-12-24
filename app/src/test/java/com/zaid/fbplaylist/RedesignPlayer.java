package com.zaid.fbplaylist;

import android.content.Context;
import android.view.View;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

import java.util.concurrent.TimeUnit;

/**
 * Landscape player captures. His player frame is a landscape phone, and the app's own landscape path moves the
 * tool chips into the single control row, so this is the only configuration that can be compared with his drawing.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "ar-w740dp-h360dp-xhdpi", application = android.app.Application.class)
public class RedesignPlayer {

    MainActivity start(String scheme) {
        RuntimeEnvironment.getApplication().getSharedPreferences("pl", Context.MODE_PRIVATE)
                .edit().putString("scheme", scheme).apply();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        ShadowLooper.idleMainLooper(4000, TimeUnit.MILLISECONDS);
        PlaylistStore.ListInfo anime = a.store.createList("أقلام ومسلسلات");
        if (anime != null) {
            a.store.switchTo(anime.id);
            a.store.addAll(java.util.Arrays.asList(
                    "https://www.facebook.com/watch/?v=2001", "https://www.facebook.com/watch/?v=2002",
                    "https://www.facebook.com/watch/?v=2003"), "الجزء %d");
            a.store.setResume(2, 380); a.store.setDuration(2, 620);
        }
        a.refreshHomeText();
        return a;
    }

    void shoot(String scheme) throws Exception {
        MainActivity a = start(scheme);
        a.findViewById(R.id.empty_panel).setVisibility(View.GONE);
        a.findViewById(R.id.home_fab_add).setVisibility(View.GONE);
        a.idx = 2; a.updateInfo();
        a.findViewById(R.id.seek_row).setVisibility(View.VISIBLE);
        ((android.widget.SeekBar) a.findViewById(R.id.seek)).setProgress(120);
        ((TextView) a.findViewById(R.id.seek_pos)).setText("01:23");
        ((TextView) a.findViewById(R.id.seek_dur)).setText("05:40");
        a.started = true; a.playing = true; a.updatePlayIcon();
        a.showControls();
        a.applyLayout();
        ShadowLooper.idleMainLooper();
        RedesignShots.snap(a.getWindow().getDecorView(), scheme + "_08_player_land");
    }

    @Test public void blue() throws Exception { shoot("blue"); }
    @Test public void purple() throws Exception { shoot("purple"); }
    @Test public void green() throws Exception { shoot("green"); }
    @Test public void red() throws Exception { shoot("red"); }
    @Test public void pink() throws Exception { shoot("pink"); }
    @Test public void gold() throws Exception { shoot("gold"); }
}
