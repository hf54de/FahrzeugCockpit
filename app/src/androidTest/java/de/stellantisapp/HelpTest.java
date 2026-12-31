package de.stellantisapp;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.io.FileOutputStream;
import java.util.List;
import java.util.Scanner;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion=29)
public class HelpTest {
    @Test public void inlineImagesSpacingAndChapterNavigationWorkInBothLanguages()throws Exception{
        Instrumentation instrumentation=InstrumentationRegistry.getInstrumentation();Context context=instrumentation.getTargetContext();
        assumeTrue("Help tests use only an unsigned-in emulator",new SecureSessionStore(context).read()==null);
        Activity activity=instrumentation.startActivitySync(new Intent(context,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation.waitForIdleSync();
        try{
            for(String language:new String[]{"de","en"}){
                List<HelpContent.Topic> topics;
                try(Scanner input=new Scanner(context.getAssets().open("help/"+language+".md"),"UTF-8")){topics=HelpContent.parse(input.useDelimiter("\\A").next());}
                instrumentation.runOnMainSync(()->{AppText.language(language);LoginHelp.show(activity);});instrumentation.waitForIdleSync();
                instrumentation.runOnMainSync(()->{ListView menu=root("help_topics").findViewWithTag("help_topics");menu.performItemClick(null,0,0);});
                instrumentation.waitForIdleSync();
                for(int index=0;index<10;index++){
                    final int chapter=index;
                    instrumentation.runOnMainSync(()->{
                        View root=root("help_topic_content");LinearLayout content=root.findViewWithTag("help_topic_content");
                        for(int i=0;i<content.getChildCount();i++)if(content.getChildAt(i) instanceof ImageView){ImageView picture=(ImageView)content.getChildAt(i);assertTrue("Frame preserves touch feedback",picture.getForeground() instanceof android.graphics.drawable.LayerDrawable);if("help_image_settings".equals(picture.getTag())){assertEquals(442,picture.getDrawable().getIntrinsicWidth());assertEquals(866,picture.getDrawable().getIntrinsicHeight());}}
                        assertEquals(topics.get(chapter).title,((TextView)root.findViewWithTag("help_topic_title")).getText().toString());
                        assertEquals(chapter==0,root.findViewWithTag("help_previous")==null);
                        assertSame(content.getChildAt(content.getChildCount()-1),root.findViewWithTag("help_topic_navigation"));
                        if(chapter==1){
                            ImageView image=root.findViewWithTag("help_image_main");assertNotNull(image);
                            assertEquals(content.getWidth()-content.getPaddingLeft()-content.getPaddingRight(),image.getWidth());
                            assertEquals(image.getWidth()*image.getDrawable().getIntrinsicHeight()/(float)image.getDrawable().getIntrinsicWidth(),image.getHeight(),2f);
                            assertEquals(-2,image.getLayoutParams().height);capture(context,root,"help-inline-"+language);
                        }
                        if(chapter==3){
                            boolean spaced=false;for(int i=0;i<content.getChildCount();i++)if(content.getChildAt(i) instanceof TextView){String text=((TextView)content.getChildAt(i)).getText().toString();if(text.contains("• "))spaced=text.contains("\n\n• ");}
                            assertTrue("Remote commands must have space between list items",spaced);capture(context,root,"help-spacing-"+language);
                        }
                        if(chapter==8)capture(context,root,"help-heading-"+language);
                        ScrollView scroll=root.findViewWithTag("help_topic_scroll");scroll.scrollTo(0,content.getHeight());
                        Button next=root.findViewWithTag("help_next");
                        assertEquals(chapter==9?(language.equals("de")?"Zur Themenübersicht":"Back to topics"):(language.equals("de")?"Nächstes Thema":"Next topic"),next.getText().toString());
                    });instrumentation.waitForIdleSync();
                    instrumentation.runOnMainSync(()->{if(chapter==3)capture(context,root("help_topic_content"),"help-navigation-"+language);root("help_topic_content").findViewWithTag("help_next").performClick();});
                    instrumentation.waitForIdleSync();
                }
                instrumentation.runOnMainSync(()->{ListView menu=root("help_topics").findViewWithTag("help_topics");menu.performItemClick(null,9,9);});instrumentation.waitForIdleSync();
                for(int index=9;index>0;index--){
                    final int chapter=index;
                    instrumentation.runOnMainSync(()->{
                        View root=root("help_topic_content");
                        assertEquals(topics.get(chapter).title,((TextView)root.findViewWithTag("help_topic_title")).getText().toString());
                        root.findViewWithTag("help_previous").performClick();
                    });instrumentation.waitForIdleSync();
                }
                instrumentation.runOnMainSync(()->{View root=root("help_topic_content");assertNull(root.findViewWithTag("help_previous"));root.findViewById(android.R.id.button1).performClick();});instrumentation.waitForIdleSync();
            }
        }finally{instrumentation.runOnMainSync(()->{AppText.language("de");activity.finish();});}
    }

    @Test public void offlineHelpNavigatesBothLanguagesAndEnlargesScreenshots()throws Exception{
        Instrumentation instrumentation=InstrumentationRegistry.getInstrumentation();Context context=instrumentation.getTargetContext();
        assumeTrue("Help tests use only an unsigned-in emulator",new SecureSessionStore(context).read()==null);
        Activity activity=instrumentation.startActivitySync(new Intent(context,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrumentation.waitForIdleSync();
        try{
            for(String language:new String[]{"de","en"}){
                instrumentation.runOnMainSync(()->{AppText.language(language);LoginHelp.show(activity);});instrumentation.waitForIdleSync();
                instrumentation.runOnMainSync(()->{
                    View root=root("help_topics");ListView topics=root.findViewWithTag("help_topics");assertEquals(10,topics.getCount());
                    capture(context,root,"help-topics-"+language);topics.performItemClick(null,8,8);
                });instrumentation.waitForIdleSync();
                instrumentation.runOnMainSync(()->{
                    View root=root("help_topic_content");assertNotNull(root.findViewWithTag("help_image_remote-renew"));
                    assertTrue(root.findViewWithTag("help_topic_scroll").isShown());capture(context,root,"help-reset-"+language);
                    root.findViewById(android.R.id.button2).performClick();
                });instrumentation.waitForIdleSync();
                instrumentation.runOnMainSync(()->{ListView topics=root("help_topics").findViewWithTag("help_topics");topics.performItemClick(null,1,1);});
                instrumentation.waitForIdleSync();
                instrumentation.runOnMainSync(()->{View preview=root("help_topic_content").findViewWithTag("help_image_main");assertNotNull(preview);preview.performClick();});
                instrumentation.waitForIdleSync();
                instrumentation.runOnMainSync(()->{
                    View root=root("help_image_enlarged"),image=root.findViewWithTag("help_image_enlarged");assertTrue(image.isShown());
                    assertTrue(image.getWidth()>0&&image.getHeight()>0);capture(context,root,"help-image-"+language);root.findViewWithTag("help_image_close").performClick();
                });instrumentation.waitForIdleSync();
                instrumentation.runOnMainSync(()->{View root=root("help_topic_content");assertTrue(root.isShown());root.findViewById(android.R.id.button1).performClick();});
                instrumentation.waitForIdleSync();
            }
        }finally{instrumentation.runOnMainSync(()->{AppText.language("de");activity.finish();});}
    }
    private static View root(String tag){
        for(View root:WindowInspector.getGlobalWindowViews())if(root.isShown()&&root.findViewWithTag(tag)!=null)return root;
        throw new AssertionError("Help window missing: "+tag);
    }
    private static void capture(Context context,View root,String name){
        Bitmap bitmap=Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888);
        try(FileOutputStream output=new FileOutputStream(new File(context.getExternalFilesDir(null),name+".png"))){root.draw(new Canvas(bitmap));assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,output));}
        catch(Exception error){throw new AssertionError(error);}finally{bitmap.recycle();}
    }
}
