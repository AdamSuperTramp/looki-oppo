package com.adam.lookiwidget;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SyncJobService extends JobService {
    private static final int JOB_ID = 20261225;
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    public static void schedule(Context context) {
        ComicStore store = new ComicStore(context);
        long intervalMs = store.getIntervalMinutes() * 60L * 1000L;
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        if (scheduler == null) return;

        ComponentName service = new ComponentName(context, SyncJobService.class);
        JobInfo job = new JobInfo.Builder(JOB_ID, service)
                .setPeriodic(intervalMs)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
                .build();
        scheduler.schedule(job);
    }

    public static void cancel(Context context) {
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        if (scheduler != null) scheduler.cancel(JOB_ID);
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        final Context appCtx = getApplicationContext();
        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    SyncRunner.sync(appCtx, 3);
                } finally {
                    jobFinished(params, false);
                }
            }
        });
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }
}
