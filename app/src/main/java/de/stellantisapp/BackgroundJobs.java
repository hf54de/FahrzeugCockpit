package de.stellantisapp;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;

final class BackgroundJobs {
    private static final int ID=21401;
    static boolean restore(Context context){
        return restore(new BackgroundSettings(context),()->configure(context),text->BackgroundTrace.add(context,text));
    }
    static boolean restore(BackgroundSettings settings,Runnable schedule,java.util.function.Consumer<String> trace){
        try{schedule.run();return true;}
        catch(Exception error){
            settings.prefs.edit().putString("job_status",settings.enabled()?AppText.text("Hintergrundaufzeichnung bleibt aktiviert; Android-Auftrag konnte nicht eingeplant werden. Erneuter Versuch beim nächsten App-Start."):AppText.text("Android-Planung fehlgeschlagen; gespeicherte Hintergrund-Einstellung bleibt erhalten.")).apply();
            trace.accept(AppText.text("Android-Planung fehlgeschlagen; gespeicherte Hintergrund-Einstellung bleibt erhalten."));
            return false;
        }
    }
    static void configure(Context context){
        BackgroundSettings settings=new BackgroundSettings(context);JobScheduler scheduler=context.getSystemService(JobScheduler.class);
        if(!settings.enabled()){scheduler.cancel(ID);return;}
        long period=settings.minutes()*60000L;JobInfo existing=scheduler.getPendingJob(ID);
        if(existing!=null&&existing.getIntervalMillis()==period)return;
        JobInfo job=new JobInfo.Builder(ID,new ComponentName(context,BackgroundPollJob.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(period).setPersisted(true).build();
        if(scheduler.schedule(job)!=JobScheduler.RESULT_SUCCESS)throw new IllegalStateException(AppText.text("Hintergrundabrufe konnten nicht geplant werden."));
    }
}
