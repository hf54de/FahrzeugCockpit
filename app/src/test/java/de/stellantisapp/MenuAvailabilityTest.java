package de.stellantisapp;
import org.junit.Test;
import static org.junit.Assert.*;
public class MenuAvailabilityTest {
    @Test public void diagnosticsAboutAndUpdateChecksStayAvailableDuringRequests(){for(int id:new int[]{7,8,11})assertTrue(MenuAvailability.allowed(id,true));}
    @Test public void vehicleAndAuthenticationChangesRemainBlockedDuringRequests(){for(int id:new int[]{1,2,3,4,5,6}){assertFalse(MenuAvailability.allowed(id,true));assertTrue(MenuAvailability.allowed(id,false));}}
}
