package de.stellantisapp;

import org.junit.Test;
import org.junit.After;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class ManualCommandLogTest {
    @After public void german(){AppText.language("de");}
    @Test public void manualLockRecordsEachTransmissionStageOnce()throws Exception{
        AppText.language("de");List<String> events=new ArrayList<>();ManualCommandLog log=new ManualCommandLog(RemoteCommand.LOCK,events::add);
        log.start();log.sending();log.progress(": gesendet – Bestätigung abwarten …");log.progress("vom Fahrzeughersteller akzeptiert");log.progress("vom Fahrzeughersteller akzeptiert");log.progress("an das Fahrzeug weitergeleitet");
        log.reply(new RemoteMqtt.Result(true,"unused",new JSONObject()));log.finish(true);
        assertEquals(6,events.size());assertTrue(events.get(1).contains("Sendeversuch 1"));assertTrue(events.get(5).contains("bestätigt"));
    }
    @Test public void retriesAndFinalMissingConfirmationRemainVisible()throws Exception{
        AppText.language("de");List<String> events=new ArrayList<>();ManualCommandLog log=new ManualCommandLog(RemoteCommand.CHARGE_STOP,events::add);
        log.start();for(int i=0;i<3;i++){log.sending();log.reply(new RemoteMqtt.Result(false,"unused",new JSONObject()));}log.finish(false);
        assertTrue(events.stream().anyMatch(x->x.contains("Sendeversuch 3")));assertTrue(events.get(events.size()-1).contains("ohne abschließende Bestätigung"));
    }
    @Test public void arbitraryProgressAndRawFailureDataNeverEnterLog()throws Exception{
        List<String> events=new ArrayList<>();ManualCommandLog log=new ManualCommandLog(RemoteCommand.LOCK,events::add);
        log.start();log.sending();log.progress("SECRET_PASSWORD");
        log.reply(new RemoteMqtt.Result(false,"SECRET_TOKEN",new JSONObject().put("reason","SECRET_VIN").put("return_code","SECRET_CODE")));log.finish(false);
        assertFalse(String.join("\n",events).contains("SECRET"));
    }
    @Test public void numericServiceCodeIsKeptWithoutClaimingExecutionFailed()throws Exception{
        List<String> events=new ArrayList<>();ManualCommandLog log=new ManualCommandLog(RemoteCommand.LOCK,events::add);log.sending();
        log.reply(new RemoteMqtt.Result(false,"unused",new JSONObject().put("return_code","506")));assertTrue(events.get(1).contains("506"));assertTrue(events.get(1).contains("nicht abschließend bestätigt"));
    }
    @Test public void cancelledOperationDoesNotRecordLateCallbacks(){
        List<String> events=new ArrayList<>();ManualCommandLog log=new ManualCommandLog(RemoteCommand.UNLOCK,events::add);log.start();log.cancel();int count=events.size();
        log.progress(": gesendet – Bestätigung abwarten …");log.error();log.finish(false);assertEquals(count,events.size());
    }
    @Test public void freshTargetStateCanCompleteWithoutAnotherSend(){
        List<String> events=new ArrayList<>();ManualCommandLog log=new ManualCommandLog(RemoteCommand.LOCK,events::add);log.start();log.sending();log.finish(true);
        assertTrue(events.get(events.size()-1).contains("aktueller Fahrzeugdaten"));
    }
    @Test public void logFollowsEnglishLanguage(){
        AppText.language("en");List<String> events=new ArrayList<>();ManualCommandLog log=new ManualCommandLog(RemoteCommand.LOCK,events::add);log.start();log.sending();
        assertTrue(events.get(0).startsWith("Manual remote command"));assertTrue(events.get(1).contains("Send attempt 1"));
    }
}
