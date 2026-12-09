package de.stellantisapp;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

/** Android port of the integration's InWebo SHA-256/OAEP protocol. */
final class OtpCrypto {
    private static final BigInteger EXPONENT=BigInteger.valueOf(17);
    static byte[] sha(byte[] data) throws Exception {return MessageDigest.getInstance("SHA-256").digest(data);}
    static String hash(String text) throws Exception {return hex(sha(text.getBytes(StandardCharsets.UTF_8)));}
    static byte[] unhex(String text) {
        if(text==null||text.length()%2!=0)throw new IllegalArgumentException(AppText.text("Ungültige Fernsteuerungs-Schlüsseldaten."));
        byte[] bytes=new byte[text.length()/2];
        for(int i=0;i<bytes.length;i++){int hi=Character.digit(text.charAt(2*i),16),lo=Character.digit(text.charAt(2*i+1),16);if(hi<0||lo<0)throw new IllegalArgumentException(AppText.text("Ungültige Fernsteuerungs-Schlüsseldaten."));bytes[i]=(byte)((hi<<4)|lo);}
        return bytes;
    }
    static String hex(byte[] bytes){StringBuilder text=new StringBuilder();for(byte b:bytes)text.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return text.toString();}
    static byte[] random(int length){byte[] bytes=new byte[length];new SecureRandom().nextBytes(bytes);return bytes;}
    static byte[] aes(byte[] key,byte[] bytes,boolean encrypt) throws Exception {
        Cipher cipher=Cipher.getInstance("AES/ECB/NoPadding");cipher.init(encrypt?Cipher.ENCRYPT_MODE:Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"));return cipher.doFinal(bytes);
    }
    static byte[] mgf(byte[] seed,int length) throws Exception {
        byte[] output=new byte[length];
        for(int counter=0,offset=0;offset<length;counter++){
            byte[] input=Arrays.copyOf(seed,seed.length+4);byte[] number=ByteBuffer.allocate(4).putInt(counter).array();System.arraycopy(number,0,input,seed.length,4);
            byte[] hash=sha(input);int count=Math.min(hash.length,length-offset);System.arraycopy(hash,0,output,offset,count);offset+=count;
        }return output;
    }
    static byte[] xor(byte[] first,byte[] second){byte[] output=new byte[first.length];for(int i=0;i<first.length;i++)output[i]=(byte)(first[i]^second[i]);return output;}
    static byte[] fixed(BigInteger number,int length){byte[] input=number.toByteArray(),output=new byte[length];int n=Math.min(input.length,length);System.arraycopy(input,input.length-n,output,length-n,n);return output;}
    static byte[] encode(byte[] message,int size,byte[] seed) throws Exception {
        if(seed.length!=32||message.length>size-66)throw new IllegalArgumentException(AppText.text("Ungültige OTP-Blocklänge."));
        byte[] db=new byte[size-33];System.arraycopy(sha(new byte[0]),0,db,0,32);int separator=db.length-message.length-1;db[separator]=1;System.arraycopy(message,0,db,separator+1,message.length);
        byte[] maskedDb=xor(db,mgf(seed,db.length)),maskedSeed=xor(seed,mgf(maskedDb,32));byte[] encoded=new byte[size];
        System.arraycopy(maskedSeed,0,encoded,1,32);System.arraycopy(maskedDb,0,encoded,33,maskedDb.length);return encoded;
    }
    static byte[] decode(byte[] encoded) throws Exception {
        if(encoded.length<66)throw new IllegalArgumentException(AppText.text("Ungültige OTP-Antwort."));
        byte[] maskedSeed=Arrays.copyOfRange(encoded,1,33),maskedDb=Arrays.copyOfRange(encoded,33,encoded.length);
        byte[] seed=xor(maskedSeed,mgf(maskedDb,32)),db=xor(maskedDb,mgf(seed,maskedDb.length));
        int invalid=encoded[0]&255;byte[] labelHash=sha(new byte[0]);for(int i=0;i<32;i++)invalid|=(db[i]^labelHash[i])&255;
        int separator=32;while(separator<db.length&&db[separator]==0)separator++;
        if(invalid!=0||separator>=db.length||db[separator]!=1)throw new IllegalArgumentException(AppText.text("Die OTP-Antwort konnte nicht geprüft werden."));
        return Arrays.copyOfRange(db,separator+1,db.length);
    }
    static String encrypt(byte[] message,String modulusHex) throws Exception {
        BigInteger modulus=new BigInteger(modulusHex,16);int size=(modulus.bitLength()+7)/8;
        return hex(fixed(new BigInteger(1,encode(message,size,random(32))).modPow(EXPONENT,modulus),size));
    }
    static String publicUnwrap(String ciphertext,String modulusHex) throws Exception {
        BigInteger modulus=new BigInteger(modulusHex,16);int size=(modulus.bitLength()+7)/8;byte[] input=unhex(ciphertext);
        if(input.length==0||input.length%size!=0)throw new IllegalArgumentException(AppText.text("Ungültige OTP-Schlüssellänge."));
        java.io.ByteArrayOutputStream output=new java.io.ByteArrayOutputStream();
        for(int offset=0;offset<input.length;offset+=size){BigInteger block=new BigInteger(1,Arrays.copyOfRange(input,offset,offset+size));if(block.compareTo(modulus)>=0)throw new IllegalArgumentException(AppText.text("Ungültiger OTP-Schlüssel."));output.write(decode(fixed(block.modPow(EXPONENT,modulus),size)));}
        return hex(output.toByteArray());
    }
    static String code(String k1,String challenge,String secret) throws Exception {
        byte[] hash=sha((k1+":"+challenge+":"+secret).getBytes(StandardCharsets.UTF_8));
        long first=ByteBuffer.wrap(hash,0,4).getInt()&0x0fffffffL,second=ByteBuffer.wrap(hash,4,4).getInt()&1023L;
        long number=first*1024+second;String alphabet="abcdefghijklmnopqrstuvwxyz0123456789";StringBuilder result=new StringBuilder();
        if(number==0)return "0";
        while(number>0){result.append(alphabet.charAt((int)(number%36)));number/=36;}return result.toString();
    }
}
