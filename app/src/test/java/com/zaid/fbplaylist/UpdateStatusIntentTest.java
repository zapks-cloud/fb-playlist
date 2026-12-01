package com.zaid.fbplaylist;

import static org.junit.Assert.*;
import android.content.Context;
import android.content.Intent;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class UpdateStatusIntentTest {
    @Test public void installerAnswerReachesOurReceiver() {
        Context c = ApplicationProvider.getApplicationContext();
        Intent i = Updater.statusIntent(c);
        assertEquals(UpdateReceiver.class.getName(), i.getComponent().getClassName());
        assertFalse(c.getPackageManager().queryBroadcastReceivers(i, 0).isEmpty());
        Intent old = new Intent(Updater.ACTION_STATUS).setPackage(c.getPackageName());
        assertTrue("the old package-only intent matched no receiver", c.getPackageManager().queryBroadcastReceivers(old, 0).isEmpty());
    }
}
