package de.stellantisapp;

import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import org.json.JSONObject;

/** One user-approved operation, with finite attempts; delays never occupy the shared I/O queue. */
final class RemoteCommandRunner {
    static final int MAX_ATTEMPTS=3;
    static final long RETRY_DELAY=60000;
    interface Delay {void after(long millis,Runnable action);}
    interface Operations {
        VehicleSnapshot readState(long started) throws Exception;
        RemoteMqtt.Result send(VehicleSnapshot state,Consumer<String> progress) throws Exception;
    }
    private final RemoteCommand command;
    private final Executor io;
    private final Delay delay;
    private final Operations operations;
    private final Consumer<String> progress;
    private final Consumer<RemoteMqtt.Result> complete;
    private final LongSupplier clock;
    private VehicleSnapshot state;
    private int attempts;
    private long started;
    private volatile boolean cancelled,finished;
    RemoteCommandRunner(RemoteCommand command,VehicleSnapshot initial,Executor io,Delay delay,Operations operations,Consumer<String> progress,Consumer<RemoteMqtt.Result> complete,LongSupplier clock){
        this.command=command;this.state=initial;this.io=io;this.delay=delay;this.operations=operations;this.progress=progress;this.complete=complete;this.clock=clock;
    }
    void start(){started=clock.getAsLong();io.execute(this::attempt);}
    void cancel(){cancelled=true;}
    boolean allowed(){return !cancelled&&!finished;}
    private void attempt(){
        if(!allowed())return;
        if(attempts>0){
            try{
                VehicleSnapshot fresh=operations.readState(started);
                if(!RemoteCommandState.reached(command,fresh,started,clock.getAsLong())&&!CommandRetryPolicy.usable(command,fresh,started,clock.getAsLong()))throw new java.io.IOException();
                state=fresh;
            }catch(Exception error){
                finish(new RemoteMqtt.Result(false,command.label()+(AppText.english()?": status check failed; no further command sent. Check vehicle state.":": Statusprüfung fehlgeschlagen; kein weiterer Befehl gesendet. Bitte Fahrzeugstatus prüfen."),new JSONObject(),false));return;
            }
            if(!allowed())return;
            if(RemoteCommandState.reached(command,state,started,clock.getAsLong())){
                finish(new RemoteMqtt.Result(true,command.label()+AppText.text(": gewünschter Fahrzeugstatus bestätigt; keine Wiederholung nötig."),new JSONObject()));return;
            }
        }
        int maximum=RemoteCommandState.repeatable(command)?MAX_ATTEMPTS:1;
        if(attempts>=maximum){finish(new RemoteMqtt.Result(false,command.label()+AppText.text(": Befehl nicht bestätigt. Bitte Fahrzeugstatus prüfen."),new JSONObject()));return;}
        attempts++;
        String prefix=command.label()+AppText.text(" · Versuch ")+attempts+"/"+maximum+": ";
        long nextAttemptAt=clock.getAsLong()+RETRY_DELAY;
        RemoteMqtt.Result result;
        try{result=operations.send(state,text->{if(allowed())progress.accept(prefix+text);});}
        catch(Exception error){result=new RemoteMqtt.Result(false,AppText.text("Senden oder Bestätigung fehlgeschlagen")+(CommandRetryPolicy.retryable(error)?"":(AppText.english()?". No automatic retry.":". Keine automatische Wiederholung.")),new JSONObject(),CommandRetryPolicy.retryable(error));}
        if(!allowed())return;
        if(result.completed){finish(result);return;}
        if(maximum==1||!result.retryable){finish(result);return;}
        if(attempts>=maximum){attempt();return;}
        progress.accept(prefix+result.message+AppText.text(". Fahrzeugstatus wird vor einer Wiederholung geprüft."));
        delay.after(Math.max(0,nextAttemptAt-clock.getAsLong()),()->{if(allowed())io.execute(this::attempt);});
    }
    private void finish(RemoteMqtt.Result result){if(!allowed())return;finished=true;complete.accept(result);}
}
