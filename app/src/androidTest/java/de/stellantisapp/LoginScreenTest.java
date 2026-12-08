package de.stellantisapp;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeFalse;

@RunWith(AndroidJUnit4.class)
public class LoginScreenTest {
    @Test public void loginControlsAreVisibleAndRenderWithoutAnAccount() throws Exception {
        android.app.Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Context context = instrumentation.getTargetContext();
        // Never capture a real account or a populated credential form.
        assumeFalse(new SecureSessionStore(context).read() != null);
        Activity activity = instrumentation.startActivitySync(new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation.waitForIdleSync();
        try {
            instrumentation.runOnMainSync(() -> {
                View decor = activity.getWindow().getDecorView();
                ArrayList<View> buttons = new ArrayList<>();
                decor.findViewsWithText(buttons, "Bei MyOpel anmelden", View.FIND_VIEWS_WITH_TEXT);
                assertFalse(buttons.isEmpty());
                assertTrue(buttons.get(0).isShown());
                assertTrue(decor.getWidth() > 0 && decor.getHeight() > 0);
                Bitmap bitmap = Bitmap.createBitmap(decor.getWidth(), decor.getHeight(), Bitmap.Config.ARGB_8888);
                decor.draw(new Canvas(bitmap));
                try (FileOutputStream output = new FileOutputStream(new File(context.getExternalFilesDir(null), "qa-login.png"))) {
                    assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output));
                } catch (Exception e) { throw new AssertionError(e); }
                finally { bitmap.recycle(); }
            });
        } finally { instrumentation.runOnMainSync(activity::finish); }
    }
}
