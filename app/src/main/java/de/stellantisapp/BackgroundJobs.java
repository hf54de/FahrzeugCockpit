package de.stellantisapp;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;

final class BackgroundJobs {
    private static final int ID=21401;
    static void configure(Context context){
        BackgroundSettings settings=new BackgroundSettings(context);JobScheduler scheduler=context.getSystemService(JobScheduler.class);
        if(!settings.enabled()){scheduler.cancel(ID);return;}
        long period=settings.minutes()*60000L;JobInfo existing=scheduler.getPendingJob(ID);
        if(existing!=null&&existing.getIntervalMillis()==period)return;
        JobInfo job=new JobInfo.Builder(ID,new ComponentName(context,BackgroundPollJob.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(period).setPersisted(true).build();
        if(scheduler.schedule(job)!=JobScheduler.RESULT_SUCCESS)throw new IllegalStateException(AppText.text("Hintergrundabrufe konnten nicht geplant werden."));
    }
}
