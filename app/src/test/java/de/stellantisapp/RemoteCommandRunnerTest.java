package de.stellantisapp;

import org.junit.Test;
import org.json.JSONObject;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import static org.junit.Assert.*;

public class RemoteCommandRunnerTest {
    private static final long NOW=Instant.parse("2026-12-11T12:00:00Z").toEpochMilli();
    private static final class Fake implements RemoteCommandRunner.Operations {

        int sends,reads;boolean completed,failSend,failRead,reachOnFinalRead;String replyCode="";
        VehicleSnapshot observation=emptyObservation();
        private static VehicleSnapshot emptyObservation(){try{String at=Instant.ofEpochMilli(NOW).toString();return VehicleSnapshot.parse(new JSONObject().put("updatedAt",at).put("doorsState",new JSONObject().put("updatedAt",at)).put("preconditioning",new JSONObject().put("airConditioning",new JSONObject().put("updatedAt",at))).put("energies",new org.json.JSONArray().put(new JSONObject().put("type","Electric").put("updatedAt",at))),NOW);}catch(Exception error){throw new AssertionError(error);}}
        public VehicleSnapshot readState(long started)throws Exception{reads++;if(reachOnFinalRead&&reads==3)return lock("Locked",NOW,false);if(failRead)throw new java.io.IOException();return observation;}
        public RemoteMqtt.Result send(VehicleSnapshot state,Consumer<String> progress)throws Exception{sends++;if(failSend)throw new java.io.IOException("synthetic");JSONObject response=new JSONObject();if(!replyCode.isEmpty())response.put("return_code",replyCode);return new RemoteMqtt.Result(completed,"synthetic",response);}
    }
    private static final class Run {
        final Fake operations=new Fake();final List<Runnable> waits=new ArrayList<>();final List<String> statuses=new ArrayList<>();final List<RemoteMqtt.Result> results=new ArrayList<>();
        final RemoteCommandRunner runner;
        Run(RemoteCommand command){runner=new RemoteCommandRunner(command,null,Runnable::run,(millis,action)->{assertEquals(60000,millis);waits.add(action);},operations,statuses::add,results::add,()->NOW);}
        void next(){waits.remove(0).run();}
    }
    @Test public void successfulAcknowledgementNeverRetries(){Run r=new Run(RemoteCommand.LOCK);r.operations.completed=true;r.runner.start();assertEquals(1,r.operations.sends);assertTrue(r.waits.isEmpty());assertTrue(r.results.get(0).completed);}
    @Test public void missingAcknowledgementStopsAfterExactlyThreeSends(){Run r=new Run(RemoteCommand.LOCK);r.runner.start();assertTrue(r.results.isEmpty());r.next();r.next();assertEquals(3,r.operations.sends);assertEquals(3,r.operations.reads);assertTrue(r.waits.isEmpty());assertEquals(1,r.results.size());assertFalse(r.results.get(0).completed);}
    @Test public void freshReachedStateAvoidsDuplicateSend()throws Exception{Run r=new Run(RemoteCommand.LOCK);r.runner.start();r.operations.observation=lock("Locked",NOW,false);r.next();assertEquals(1,r.operations.sends);assertTrue(r.results.get(0).completed);assertTrue(r.waits.isEmpty());}
    @Test public void staleOrCachedStatePreventsFurtherSending()throws Exception{for(VehicleSnapshot state:new VehicleSnapshot[]{lock("Locked",NOW-1,false),lock("Locked",NOW,true)}){Run r=new Run(RemoteCommand.LOCK);r.operations.observation=state;r.runner.start();r.next();assertEquals(1,r.operations.sends);assertFalse(r.results.get(0).completed);assertTrue(r.waits.isEmpty());}}
    @Test public void failedStatusReadStopsWithoutAnotherSend(){Run r=new Run(RemoteCommand.CLIMATE_STOP);r.operations.failSend=true;r.operations.failRead=true;r.runner.start();r.next();assertEquals(1,r.operations.sends);assertFalse(r.results.get(0).completed);assertTrue(r.waits.isEmpty());}
    @Test public void hornAndLightsNeverRepeat(){for(RemoteCommand command:new RemoteCommand[]{RemoteCommand.HORN,RemoteCommand.LIGHTS}){Run r=new Run(command);r.runner.start();assertEquals(1,r.operations.sends);assertEquals(0,r.operations.reads);assertTrue(r.waits.isEmpty());assertEquals(1,r.results.size());}}
    @Test public void cancelledWaitCannotSendAgain(){Run r=new Run(RemoteCommand.UNLOCK);r.runner.start();r.runner.cancel();r.next();assertEquals(1,r.operations.sends);assertEquals(0,r.operations.reads);assertTrue(r.results.isEmpty());}
    @Test public void lastStateCheckCanResolveThirdUnconfirmedAttempt()throws Exception{
        Run r=new Run(RemoteCommand.LOCK);r.runner.start();r.next();
        r.operations.reachOnFinalRead=true;r.next();assertTrue(r.results.get(0).completed);assertEquals(3,r.operations.sends);
    }
    private static VehicleSnapshot lock(String state,long at,boolean cached)throws Exception{return VehicleSnapshot.parse(new JSONObject().put("_appCached",cached).put("doorsState",new JSONObject().put("lockedStates",state).put("updatedAt",Instant.ofEpochMilli(at).toString())),NOW);}
    @Test public void stateChecksAreSpecificDatedAndNeverInferUnknown()throws Exception{
        assertFalse(RemoteCommandState.reached(RemoteCommand.UNLOCK,lock("Locked",NOW,false),NOW,NOW));
        assertFalse(RemoteCommandState.reached(RemoteCommand.LOCK,lock("Locked",NOW+300001,false),NOW,NOW));
        assertFalse(RemoteCommandState.reached(RemoteCommand.LOCK,lock("",NOW,false),NOW,NOW));
        for(RemoteCommand command:new RemoteCommand[]{RemoteCommand.CHARGE_START,RemoteCommand.CHARGE_STOP,RemoteCommand.CLIMATE_START,RemoteCommand.CLIMATE_STOP,RemoteCommand.LIMIT80_ON,RemoteCommand.LIMIT80_OFF}){
            JSONObject energy=new JSONObject().put("type","Electric").put("updatedAt",Instant.ofEpochMilli(NOW).toString()).put("extension",new JSONObject().put("electric",new JSONObject().put("charging",new JSONObject().put("status",command==RemoteCommand.CHARGE_START?"InProgress":"Stopped").put("type",command==RemoteCommand.LIMIT80_ON?"Partial":"Full"))));
            VehicleSnapshot value=VehicleSnapshot.parse(new JSONObject().put("energies",new org.json.JSONArray().put(energy)).put("preconditioning",new JSONObject().put("airConditioning",new JSONObject().put("status",command==RemoteCommand.CLIMATE_START?"Enabled":"Disabled").put("updatedAt",Instant.ofEpochMilli(NOW).toString()))),NOW);
            assertTrue(command.name(),RemoteCommandState.reached(command,value,NOW,NOW));
            assertFalse(command.name(),RemoteCommandState.reached(command,value,NOW+1,NOW+1));
        }
    }
    @Test public void explicitRejectionsNeverRetry(){for(String code:new String[]{"400","113"}){Run r=new Run(RemoteCommand.CLIMATE_START);r.operations.replyCode=code;r.runner.start();assertEquals(1,r.operations.sends);assertTrue(r.waits.isEmpty());assertFalse(r.results.get(0).retryable);}}
    @Test public void absentStatusStopsWithoutAnotherSend(){Run r=new Run(RemoteCommand.LOCK);r.operations.observation=null;r.runner.start();r.next();assertEquals(1,r.operations.sends);assertTrue(r.waits.isEmpty());assertFalse(r.results.get(0).completed);}

}
