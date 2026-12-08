package de.stellantisapp;

import org.json.JSONObject;
import org.junit.Test;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import static org.junit.Assert.*;

public class OtpCryptoTest {
    @Test public void sha256MatchesPublishedKnownVector() throws Exception {assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",OtpCrypto.hash("abc"));}
    @Test public void aesMatchesNistBlockVector() throws Exception {
        byte[] key=OtpCrypto.unhex("000102030405060708090a0b0c0d0e0f"),plain=OtpCrypto.unhex("00112233445566778899aabbccddeeff");
        byte[] encrypted=OtpCrypto.aes(key,plain,true);assertEquals("69c4e0d86a7b0430d8cdb78070b4c55a",OtpCrypto.hex(encrypted));assertArrayEquals(plain,OtpCrypto.aes(key,encrypted,false));
    }
    @Test public void publicOaepUnwrapSupportsFactoryMultiBlockKey() throws Exception {
        KeyPair factory=OtpProtocolFixture.pair(),online=OtpProtocolFixture.pair();byte[] modulus=OtpCrypto.unhex(OtpProtocolFixture.modulus(online));
        String wrapped=OtpProtocolFixture.signed(modulus,factory);assertEquals(OtpCrypto.hex(modulus),OtpCrypto.publicUnwrap(wrapped,OtpProtocolFixture.modulus(factory)));
    }
    @Test public void publicEncryptionDecryptsUsingIndependentPrivateOperation() throws Exception {
        KeyPair key=OtpProtocolFixture.pair();byte[] plain="fixture PIN 1234".getBytes(StandardCharsets.UTF_8);
        String encrypted=OtpCrypto.encrypt(plain,OtpProtocolFixture.modulus(key));assertArrayEquals(plain,OtpProtocolFixture.decrypt(encrypted,key));
    }
    @Test public void oaepRejectsCorruptLabelAndPadding() throws Exception {
        byte[] encoded=OtpCrypto.encode(new byte[]{1,2,3},128,new byte[32]);encoded[50]^=1;
        try{OtpCrypto.decode(encoded);fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void activationAndLaterOtpReuseSameDeviceWithoutSms() throws Exception {
        OtpProtocolFixture server=new OtpProtocolFixture();JSONObject state=InWeboOtp.initial("fixture-deviceid","1234");
        InWeboOtp otp=new InWeboOtp(state,server);otp.activate("fixture-sms");assertTrue(state.getBoolean("activated"));
        assertEquals(3,server.calls);String code=new InWeboOtp(new JSONObject(state.toString()),server).nextCode();assertEquals(OtpCrypto.code(server.k1,"42",server.secret),code);assertEquals(1,server.otpCalls);
    }
    @Test public void wrongPinCannotActivateDevice() throws Exception {
        OtpProtocolFixture server=new OtpProtocolFixture();JSONObject state=InWeboOtp.initial("fixture-deviceid","9999");
        try{new InWeboOtp(state,server).activate("fixture-sms");fail();}catch(IllegalArgumentException expected){assertFalse(state.optBoolean("activated"));}
    }
    @Test public void malformedSecretNeverLeaksIntoErrorMessage() {
        try{OtpCrypto.unhex("secret-not-hex");fail();}catch(IllegalArgumentException expected){assertFalse(expected.getMessage().contains("secret-not-hex"));}
    }
    @Test public void rejectedSmsReportsTheStageBeforeThePinWasSent() throws Exception {
        JSONObject state=InWeboOtp.initial("fixture-device","1234");
        try{new InWeboOtp(state,(params,setup)->{assertTrue(setup);assertFalse(params.containsKey("pin"));return new JSONObject().put("err","NOK:CODE");}).activate("fixture-sms");fail();}
        catch(IllegalArgumentException error){assertTrue(error.getMessage().contains("SMS-Code prüfen (1/3)"));assertTrue(error.getMessage().contains("NOK:CODE"));assertFalse(error.getMessage().contains("1234"));assertFalse(error.getMessage().contains("fixture-sms"));}
    }
    @Test public void arbitraryServerErrorTextIsNeverDisplayedAsDiagnostics() throws Exception {
        try{new InWeboOtp(InWeboOtp.initial("fixture-device","1234"),(params,setup)->new JSONObject().put("err","token secret 1234 fixture-sms")).activate("fixture-sms");fail();}
        catch(IllegalArgumentException error){assertTrue(error.getMessage().contains("UNBEKANNT"));assertFalse(error.getMessage().contains("1234"));assertFalse(error.getMessage().contains("fixture-sms"));}
    }
}
