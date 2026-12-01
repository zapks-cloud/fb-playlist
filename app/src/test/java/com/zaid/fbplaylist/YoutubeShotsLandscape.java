package com.zaid.fbplaylist;

import org.robolectric.annotation.Config;

@Config(sdk = 34, qualifiers = "ar-w800dp-h360dp-land-xhdpi", application = android.app.Application.class)
public class YoutubeShotsLandscape extends YoutubeShots {
    { pre = "land_"; }
}
