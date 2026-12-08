package de.stellantisapp;

import java.net.Socket;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import static org.junit.Assert.*;

public class RemoteConnectionCloseTest {
    @Test public void socketIsClosedOutsideTheCallingThread()throws Exception{
        Thread caller=Thread.currentThread();AtomicReference<Thread> closer=new AtomicReference<>();CountDownLatch closed=new CountDownLatch(1);
        RemoteEventConnection.closeOffThread(new Socket(){@Override public void close(){closer.set(Thread.currentThread());closed.countDown();}});
        assertTrue("Cleanup must run",closed.await(3,TimeUnit.SECONDS));assertNotSame("No TLS close on the UI caller",caller,closer.get());
    }
    @Test public void failedCloseDoesNotBlockLaterCleanup()throws Exception{
        CountDownLatch recovered=new CountDownLatch(1);
        RemoteEventConnection.closeOffThread(new Socket(){@Override public void close()throws IOException{throw new IOException("test close failure");}});
        RemoteEventConnection.closeOffThread(new Socket(){@Override public void close(){recovered.countDown();}});
        assertTrue(recovered.await(3,TimeUnit.SECONDS));
        RemoteEventConnection.closeOffThread(null);
    }
}
