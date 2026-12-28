package com.timefreak7.checkin;

import android.app.job.JobParameters;
import android.app.job.JobService;

public class HourlyJob extends JobService {
    @Override
    public boolean onStartJob(JobParameters p) {
        new Thread(() -> { Sync.run(this, "Hourly"); jobFinished(p, false); }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters p) { return false; } // the next hour tries again
}
