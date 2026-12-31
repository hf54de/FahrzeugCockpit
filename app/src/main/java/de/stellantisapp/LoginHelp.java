package de.stellantisapp;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.ColorFilter;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Offline help only: opening a chapter or screenshot never changes account or vehicle state. */
final class LoginHelp {
    private static final Pattern BOLD=Pattern.compile("\\*\\*(.+?)\\*\\*");

    static AlertDialog show(Context context){
        try{
            String language=AppText.english()?"en":"de";
            List<HelpContent.Topic> topics=HelpContent.parse(read(context,"help/"+language+".md"));
            if(topics.isEmpty())throw new IOException("No help chapters");
            return showTopics(context,topics);
        }catch(IOException error){
            return new AlertDialog.Builder(context).setTitle(AppText.text("Hilfe"))
                .setMessage(AppText.english()?"Help could not be opened.":"Die Hilfe konnte nicht geöffnet werden.")
                .setPositiveButton(AppText.text("Schließen"),null).show();
        }
    }

    private static AlertDialog showTopics(Context context,List<HelpContent.Topic> topics){
        String[] titles=new String[topics.size()];for(int i=0;i<titles.length;i++)titles[i]=topics.get(i).title;
        AlertDialog dialog=new AlertDialog.Builder(context).setTitle(AppText.text("Hilfe"))
            .setItems(titles,(parent,index)->showTopic(context,topics,index))
            .setPositiveButton(AppText.text("Schließen"),null).create();
        dialog.show();dialog.getListView().setTag("help_topics");return dialog;
    }

    static AlertDialog showTopic(Context context,List<HelpContent.Topic> topics,int index){
        HelpContent.Topic topic=topics.get(index);
        LinearLayout content=new LinearLayout(context);content.setOrientation(LinearLayout.VERTICAL);
        int pad=dp(context,20);content.setPadding(pad,dp(context,8),pad,dp(context,12));
        content.setTag("help_topic_content");
        for(String block:topic.blocks()){
            Matcher image=HelpContent.IMAGE.matcher(block);
            if(image.matches()){
                addImage(context,content,image.group(2),image.group(1));continue;
            }
            boolean heading=block.startsWith("### ");
            String value=heading?block.substring(4):block.replaceAll("(?m)^- ","• ").replaceAll("\n(?=• |[0-9]+\\. )","\n\n");
            TextView text=label(context,value,heading?17:15);text.setTextIsSelectable(true);
            if(heading){
                text.setTypeface(null,Typeface.BOLD);text.setPadding(0,dp(context,10),0,dp(context,6));
                if(android.os.Build.VERSION.SDK_INT>=28)text.setAccessibilityHeading(true);
            }else text.setPadding(0,0,0,dp(context,12));
            content.addView(text,new LinearLayout.LayoutParams(-1,-2));
        }
        ScrollView scroll=new ScrollView(context);scroll.setTag("help_topic_scroll");scroll.addView(content);
        TextView title=label(context,topic.title,18);title.setTag("help_topic_title");title.setTypeface(null,Typeface.BOLD);
        title.setPadding(dp(context,20),dp(context,18),dp(context,20),dp(context,10));
        if(android.os.Build.VERSION.SDK_INT>=28)title.setAccessibilityHeading(true);
        AlertDialog dialog=new AlertDialog.Builder(context).setCustomTitle(title).setView(scroll)
            .setNegativeButton(AppText.english()?"Topics":"Themen",(parent,which)->showTopics(context,topics))
            .setPositiveButton(AppText.text("Schließen"),null).create();
        LinearLayout navigation=new LinearLayout(context);navigation.setOrientation(LinearLayout.VERTICAL);
        navigation.setTag("help_topic_navigation");navigation.setPadding(0,dp(context,8),0,0);
        if(index>0){
            Button previous=navigationButton(context,AppText.english()?"Previous topic":"Vorheriges Thema","help_previous");
            previous.setOnClickListener(v->{dialog.dismiss();showTopic(context,topics,index-1);});
            navigation.addView(previous,new LinearLayout.LayoutParams(-1,-2));
        }
        boolean last=index==topics.size()-1;
        String nextLabel=last?(AppText.english()?"Back to topics":"Zur Themenübersicht"):(AppText.english()?"Next topic":"Nächstes Thema");
        Button next=navigationButton(context,nextLabel,"help_next");
        next.setOnClickListener(v->{dialog.dismiss();if(last)showTopics(context,topics);else showTopic(context,topics,index+1);});
        navigation.addView(next,new LinearLayout.LayoutParams(-1,-2));content.addView(navigation,new LinearLayout.LayoutParams(-1,-2));
        dialog.setOnCancelListener(parent->showTopics(context,topics));dialog.show();return dialog;
    }

    private static Button navigationButton(Context context,String title,String tag){
        Button button=new Button(context);button.setTag(tag);button.setText(title);button.setAllCaps(false);
        button.setTextSize(15);button.setMinHeight(dp(context,48));return button;
    }

    private static void addImage(Context context,LinearLayout content,String path,String caption){
        Bitmap bitmap=bitmap(context,path);
        if(bitmap==null){content.addView(label(context,AppText.english()?"Screenshot unavailable.":"Abbildung nicht verfügbar.",13));return;}
        ImageView preview=new ImageView(context);preview.setImageDrawable(screenshot(bitmap,path));preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.setAdjustViewBounds(true);preview.setContentDescription(caption+(AppText.english()?". Tap to enlarge.":". Zum Vergrößern antippen."));
        preview.setTag("help_image_"+path.substring(7,path.length()-4));preview.setOnClickListener(v->showImage(context,bitmap,caption,path));
        TouchFeedback.apply(preview);frame(context,preview);content.addView(preview,new LinearLayout.LayoutParams(-1,-2));
        TextView text=label(context,caption+(AppText.english()?"\nTap to enlarge. Screenshots show the German interface.":"\nZum Vergrößern antippen."),12);
        text.setGravity(Gravity.CENTER);text.setPadding(0,dp(context,4),0,dp(context,16));content.addView(text,new LinearLayout.LayoutParams(-1,-2));
    }

    static Dialog showImage(Context context,Bitmap bitmap,String caption){
        return showImage(context,bitmap,caption,"");
    }

    private static Dialog showImage(Context context,Bitmap bitmap,String caption,String path){
        Dialog dialog=new Dialog(context,android.R.style.Theme_Material_NoActionBar);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout content=new LinearLayout(context);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(context,12),dp(context,12),dp(context,12),dp(context,12));
        TextView title=label(context,caption,16);title.setPadding(0,0,0,dp(context,10));content.addView(title,new LinearLayout.LayoutParams(-1,-2));
        ImageView image=new ImageView(context);image.setTag("help_image_enlarged");image.setImageDrawable(screenshot(bitmap,path));frame(context,image);image.setContentDescription(caption);
        image.setAdjustViewBounds(true);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        ScrollView scroll=new ScrollView(context);scroll.addView(image,new ScrollView.LayoutParams(-1,-2));content.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        Button close=new Button(context);close.setTag("help_image_close");close.setText(AppText.text("Schließen"));close.setOnClickListener(v->dialog.dismiss());content.addView(close,new LinearLayout.LayoutParams(-1,-2));
        dialog.setContentView(content);dialog.show();Window window=dialog.getWindow();if(window!=null)window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT);return dialog;
    }

    // Crop only the captured window rim; the original screenshot remains unchanged.
    private static Drawable screenshot(Bitmap bitmap,String path){
        int inset=path.equals("images/settings.png")?4:0;
        Rect source=new Rect(inset,inset,bitmap.getWidth(),bitmap.getHeight());
        return new Drawable(){
            private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
            @Override public void draw(Canvas canvas){canvas.drawBitmap(bitmap,source,getBounds(),paint);}
            @Override public int getIntrinsicWidth(){return source.width();}
            @Override public int getIntrinsicHeight(){return source.height();}
            @Override public void setAlpha(int alpha){paint.setAlpha(alpha);invalidateSelf();}
            @Override public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);invalidateSelf();}
            @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        };
    }

    private static void frame(Context context,ImageView image){
        GradientDrawable border=new GradientDrawable();
        border.setColor(Color.TRANSPARENT);border.setStroke(dp(context,1),Color.rgb(184,184,184));
        Drawable feedback=image.getForeground();
        image.setForeground(feedback==null?border:new LayerDrawable(new Drawable[]{feedback,border}));
    }

    private static TextView label(Context context,String value,int size){
        TextView view=new TextView(context);view.setTextSize(size);view.setTextColor(Color.WHITE);
        SpannableStringBuilder text=new SpannableStringBuilder();Matcher bold=BOLD.matcher(value);int start=0;
        while(bold.find()){text.append(value,start,bold.start());int from=text.length();text.append(bold.group(1));text.setSpan(new StyleSpan(Typeface.BOLD),from,text.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);start=bold.end();}
        text.append(value,start,value.length());view.setText(text);return view;
    }

    private static String read(Context context,String path)throws IOException{
        try(InputStream input=context.getAssets().open(path);ByteArrayOutputStream output=new ByteArrayOutputStream()){
            byte[] buffer=new byte[4096];int count;while((count=input.read(buffer))!=-1)output.write(buffer,0,count);
            return new String(output.toByteArray(),StandardCharsets.UTF_8);
        }
    }
    private static Bitmap bitmap(Context context,String path){
        if(!path.matches("images/[a-z0-9-]+\\.png"))return null;
        try(InputStream input=context.getAssets().open("help/"+path)){return BitmapFactory.decodeStream(input);}catch(IOException error){return null;}
    }
    private static int dp(Context context,int value){return Math.round(value*context.getResources().getDisplayMetrics().density);}
}
