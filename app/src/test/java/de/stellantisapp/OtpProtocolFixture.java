package de.stellantisapp;

import org.json.JSONObject;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAKeyGenParameterSpec;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import static org.junit.Assert.*;

/** Independent server-side RSA private operation; never talks to real services. */
final class OtpProtocolFixture implements InWeboOtp.Exchange {
    final KeyPair factory=pair(),online=pair(),ms=pair();
    String kma,serial,k0="00112233445566778899aabbccddeeff",k1="102132435465768798a9bacbdcedfe0f",secret="",pin="1234";
    int calls,otpCalls;
    static KeyPair pair(){try{KeyPairGenerator generator=KeyPairGenerator.getInstance("RSA");generator.initialize(new RSAKeyGenParameterSpec(1024,BigInteger.valueOf(17)));return generator.generateKeyPair();}catch(Exception e){throw new AssertionError(e);}}
    static String modulus(KeyPair pair){return ((RSAPublicKey)pair.getPublic()).getModulus().toString(16);}
    static String signed(byte[] data,KeyPair pair) throws Exception {
        RSAPrivateKey privateKey=(RSAPrivateKey)pair.getPrivate();StringBuilder result=new StringBuilder();
        for(int offset=0;offset<data.length;offset+=62){byte[] part=Arrays.copyOfRange(data,offset,Math.min(offset+62,data.length));
            byte[] encoded=OtpCrypto.encode(part,128,new byte[32]);result.append(OtpCrypto.hex(OtpCrypto.fixed(new BigInteger(1,encoded).modPow(privateKey.getPrivateExponent(),privateKey.getModulus()),128)));
        }return result.toString();
    }
    static byte[] decrypt(String ciphertext,KeyPair pair) throws Exception {RSAPrivateKey key=(RSAPrivateKey)pair.getPrivate();return OtpCrypto.decode(OtpCrypto.fixed(new BigInteger(ciphertext,16).modPow(key.getPrivateExponent(),key.getModulus()),128));}
    @Override public JSONObject request(Map<String,String> p,boolean setup) throws Exception {
        calls++;
        assertEquals(setup?"ActionSetup":"ActionFinalize",p.get("action"));String mode=p.get("mode");
        if(setup&&mode.equals("activate"))return new JSONObject().put("err","OK").put("Kfact",modulus(factory)).put("Kiw",signed(OtpCrypto.unhex(modulus(online)),factory)).put("pinmode","0");
        if(!setup&&mode.equals("activate")){
            serial=p.get("serial");String suppliedPin=new String(decrypt(p.get("pin"),online),StandardCharsets.UTF_8);
            if(!pin.equals(suppliedPin))return new JSONObject().put("err","NOK:PIN");
            kma=OtpCrypto.hash(pin+";"+serial).substring(0,32);assertArrayEquals(OtpCrypto.unhex(kma),decrypt(p.get("Kma"),online));
            return new JSONObject().put("err","OK").put("id","fixture-device").put("K0",OtpCrypto.hex(OtpCrypto.aes(OtpCrypto.unhex(kma),OtpCrypto.unhex(k0),true)))
                    .put("K1",OtpCrypto.hex(OtpCrypto.aes(OtpCrypto.unhex(kma),OtpCrypto.unhex(k1),true))).put("challenge","activate-challenge")
                    .put("ms_n","1").put("ms_key",signed(OtpCrypto.unhex(modulus(ms)),factory)).put("ms_id","fixture-ms").put("s_id","fixture-service");
        }
        if(mode.equals("ms")){
            byte[] random=decrypt(p.get("ms_val0"),ms);secret=OtpCrypto.hex(OtpCrypto.aes(OtpCrypto.unhex(kma),random,true));
            assertEquals(OtpCrypto.hash("activate-challenge;"+k0+";"+pin),p.get("R2"));
            return new JSONObject().put("err","OK").put("s_n","1").put("s_id","fixture-service").put("Tsync","123");
        }
        if(setup&&mode.equals("otp")){assertEquals("fixture-service",p.get("sid"));assertEquals("123",p.get("lastsync"));return new JSONObject().put("err","OK").put("challenge","otp-challenge");}
        if(!setup&&mode.equals("otp")){
            otpCalls++;assertEquals(OtpCrypto.hash("otp-challenge;"+k0+";"+serial),p.get("R0"));assertEquals(OtpCrypto.hash("otp-challenge;"+k0+";"+k1),p.get("R1"));
            k1=OtpCrypto.hash(k1+";fixture-delta").substring(0,32);return new JSONObject().put("err","OK").put("dK1","fixture-delta").put("defi","42");
        }
        throw new AssertionError("Unexpected fixture request");
    }
}
