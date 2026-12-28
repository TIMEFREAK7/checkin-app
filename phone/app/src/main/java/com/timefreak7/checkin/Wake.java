package com.timefreak7.checkin;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** The morning alarm, and the phone starting up or the app being updated (both clear alarms). */
public class Wake extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        if (i.getAction() != null) {
            Sync.job(c);
            Sync.morning(c, false);
            return;
        }
        int tries = i.getIntExtra("tries", 0);
        Sync.morning(c, true); // before the run, so tomorrow is safe whatever happens now
        PendingResult r = goAsync();
        new Thread(() -> {
            try { if (Sync.run(c, "6 AM").equals(Sync.NO_NET)) Sync.again(c, tries); } finally { r.finish(); }
        }).start();
    }
}
