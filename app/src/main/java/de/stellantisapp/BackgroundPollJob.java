package de.stellantisapp;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.atomic.AtomicBoolean;

public final class BackgroundPollJob extends JobService {
    private AtomicBoolean stopped;
    @Override public boolean onStartJob(JobParameters params){
        AtomicBoolean token=new AtomicBoolean(false);stopped=token;
        BackgroundTrace.add(this,AppText.text("Android-Hintergrundauftrag gestartet; ")+BackgroundTrace.deviceState(this));
        new BackgroundSettings(this).prefs.edit().putLong("last_job_attempt",System.currentTimeMillis()).putString("job_status",AppText.text("Von Android gestartet; wartet auf Abruf.")).apply();
        AppRuntime.IO.execute(()->{
            try{
                BackgroundSettings settings=new BackgroundSettings(this);
                if(token.get())return;
                if(!settings.enabled())return; // A service flag or visible activity does not prove a successful recent poll.
                VehicleSnapshot result=PollEngine.refresh(this,()->!token.get()&&new BackgroundSettings(this).enabled(),true);
                if(!token.get())BackgroundTrace.add(this,result==null?AppText.text("Hintergrundauftrag ohne neue Fahrzeugwerte beendet."):AppText.text("Hintergrundauftrag: Fahrzeugwerte gespeichert."));
                if(!token.get())settings.prefs.edit().putString("job_status",result==null?AppText.text("Kein Fahrzeugwert gespeichert; Sitzung oder Fahrzeugauswahl prüfen."):AppText.text("Hintergrundabruf abgeschlossen; Fahrzeugwerte gespeichert.")).apply();
            }catch(Exception error){if(!token.get())BackgroundTrace.add(this,AppText.text("Hintergrundabruf fehlgeschlagen (")+error.getClass().getSimpleName()+").");new BackgroundSettings(this).prefs.edit().putString("poll_status",error instanceof AuthenticationRequiredException?AuthenticationRequiredException.message():AppText.text("Hintergrundabruf fehlgeschlagen; Anmeldung bleibt gespeichert.")).putString("job_status",error instanceof AuthenticationRequiredException?AppText.text("Warte auf erneute MyOpel-Anmeldung."):AppText.text("Abruf fehlgeschlagen; nächster Android-Auftrag versucht es erneut.")).apply();}
            finally{new Handler(Looper.getMainLooper()).post(()->{if(!token.get())jobFinished(params,false);});}
        });
        return true;
    }
    @Override public boolean onStopJob(JobParameters params){if(stopped!=null)stopped.set(true);BackgroundTrace.add(this,AppText.text("Android hat den Hintergrundauftrag unterbrochen")+(android.os.Build.VERSION.SDK_INT>=31?AppText.text("; Grundcode ")+params.getStopReason():"")+"; "+BackgroundTrace.deviceState(this));new BackgroundSettings(this).prefs.edit().putString("job_status",AppText.text("Von Android unterbrochen")+(android.os.Build.VERSION.SDK_INT>=31?AppText.text(" (Grundcode ")+params.getStopReason()+")":"")+AppText.text("; erneuter Versuch durch Android vorgesehen.")).apply();return new BackgroundSettings(this).enabled();}
}
