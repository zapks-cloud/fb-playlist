# 7.9.2 to 7.9.3 changed files
Bug: on launch, the Home + button was drawn on top of the splash screen (the button has its own elevation, which draws above siblings declared later).

- app/src/main/res/layout/activity_main.xml: the splash layout gets android:elevation="12dp" (higher than the + button's 6dp), so the splash covers the whole screen, including the button. No Java change.
- app/src/test/java/com/zaid/fbplaylist/ScreenShots.java: new test splashCoversPlusButton (asserts splash elevation is above the button and renders the frame). It fails without the fix. Existing tests unchanged.
- app/build.gradle: versionCode 41, versionName 7.9.3.
