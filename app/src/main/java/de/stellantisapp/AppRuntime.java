package de.stellantisapp;

import android.content.Context;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONObject;

/** All token rotation, reads and commands share one queue in the application process. */
final class AppRuntime {
    static final ExecutorService IO=Executors.newSingleThreadExecutor();
    static volatile boolean visible;
    static StellantisClient client(Context context)throws Exception{
        try(java.io.InputStream input=context.getAssets().open("opel.json");java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){
            byte[] buffer=new byte[4096];int length;while((length=input.read(buffer))!=-1)out.write(buffer,0,length);
            return new StellantisClient(new JSONObject(out.toString("UTF-8").replace("\uFEFF","")),new HttpsTransport(context),new SecureSessionStore(context));
        }
    }
    static RemoteAuthorization remote(Context context,StellantisClient client){return new RemoteAuthorization(client,new SecureSessionStore(context,"remote_session","stellantis_remote_v1"),new OtpHttpsExchange());}
}
