package com.zaid.fbplaylist;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.widget.Toast;

/** Receives the installer's status. Android's own confirm screen is opened from here; a failure is shown as a short message. */
public class UpdateReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context ctx, Intent intent) {
        java.util.function.Consumer<Intent> l = Updater.statusListener;
        if (l != null) { try { l.accept(intent); return; } catch (Exception ignored) { } }
        int st = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (st == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent c = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (c != null) { c.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); try { ctx.startActivity(c); } catch (Exception e) { Toast.makeText(ctx, ctx.getString(R.string.upd_install_failed) + " [prompt: " + e.getClass().getSimpleName() + "]", Toast.LENGTH_LONG).show(); } }
            else Toast.makeText(ctx, ctx.getString(R.string.upd_install_failed) + " [no prompt intent]", Toast.LENGTH_LONG).show();
        } else if (st != PackageInstaller.STATUS_SUCCESS) {
            Toast.makeText(ctx, ctx.getString(R.string.upd_install_failed) + " [status " + st + "]", Toast.LENGTH_LONG).show();
        }
    }
}
