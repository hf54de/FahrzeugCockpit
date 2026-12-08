package de.stellantisapp;

import org.junit.Test;
import org.junit.runner.RunWith;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class OtpXmlTest {
    @Test public void parsesExpectedResponseWithoutExposingCredentials() throws Exception {
        org.json.JSONObject value=OtpHttpsExchange.parse("<?xml version=\"1.0\"?><ActionFinalize><err>OK</err><s_id>first</s_id><s_id>second</s_id><Tsync>123</Tsync></ActionFinalize>",false);
        assertEquals("OK",value.getString("err"));assertEquals(2,value.getJSONArray("s_id").length());assertEquals("123",value.getString("Tsync"));
    }
    @Test public void rejectsEntitiesAndUnexpectedDocumentRoots() throws Exception {
        for(String xml:new String[]{"<!DOCTYPE test [<!ENTITY x SYSTEM 'file:///fixture'>]><ActionSetup><err>&x;</err></ActionSetup>","<html><err>OK</err></html>"})
            try{OtpHttpsExchange.parse(xml,true);fail();}catch(java.io.IOException expected){}
    }
}
