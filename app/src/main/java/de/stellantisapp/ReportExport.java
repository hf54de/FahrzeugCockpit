package de.stellantisapp;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.widget.Toast;
import java.io.*;
import java.nio.charset.StandardCharsets;

final class ReportExport {
    static final int SAVE_DOCUMENT=92;
    private static final java.util.concurrent.ExecutorService IO=java.util.concurrent.Executors.newSingleThreadExecutor();
    private static String filename(String report){return "FahrzeugCockpit-"+(report.startsWith("FahrzeugCockpit – Betriebsprotokoll")||report.startsWith("FahrzeugCockpit – Operating log")?"Betriebsprotokoll":"Diagnosebericht")+"-"+java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS"))+".txt";}
    private static void ui(Context context,Runnable action){new Handler(Looper.getMainLooper()).post(()->{if(context instanceof Activity&&(((Activity)context).isFinishing()||((Activity)context).isDestroyed()))return;action.run();});}
    private static void notify(Context context,String text){ui(context,()->Toast.makeText(context,text,Toast.LENGTH_LONG).show());}
    static void share(Context context,String report){
        IO.execute(()->{try{
            String name=filename(report);File directory=new File(context.getCacheDir(),"crash-reports");if(!directory.isDirectory()&&!directory.mkdirs())throw new IOException();
            File file=new File(directory,name);try(OutputStream output=new FileOutputStream(file)){output.write(report.getBytes(StandardCharsets.UTF_8));}
            Uri uri=new Uri.Builder().scheme("content").authority(context.getPackageName()+".reports").appendPath("reports").appendPath(name).build();
            ui(context,()->{try{
                Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT,AppText.text("Diagnosebericht")).putExtra(Intent.EXTRA_TEXT,report).putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                send.setClipData(ClipData.newUri(context.getContentResolver(),name,uri));Intent chooser=Intent.createChooser(send,DiagnosticData.text("Bericht teilen","Share report"));if(!(context instanceof Activity))chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);context.startActivity(chooser);
            }catch(RuntimeException error){notify(context,AppText.text("Der Teilen-Dialog konnte nicht geöffnet werden."));}});
        }catch(Exception error){notify(context,AppText.text("Die Berichtsdatei konnte nicht zum Teilen vorbereitet werden."));}});
    }
    static void save(Context context,String report){
        if(Build.VERSION.SDK_INT<29){
            if(!(context instanceof Activity)){notify(context,AppText.text("Bitte den Bericht in der App öffnen."));return;}
            Intent create=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain").putExtra(Intent.EXTRA_TITLE,filename(report));
            create.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,android.provider.DocumentsContract.buildRootUri("com.android.providers.downloads.documents","downloads"));
            context.getSharedPreferences("crash_report",0).edit().putString("pending_export",report).apply();
            try{((Activity)context).startActivityForResult(create,SAVE_DOCUMENT);}catch(RuntimeException error){notify(context,AppText.text("Der Speicherdialog konnte nicht geöffnet werden."));}return;
        }
        IO.execute(()->{
            Uri uri=null;
            try{
                String name=filename(report);ContentResolver resolver=context.getContentResolver();ContentValues values=new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME,name);values.put(MediaStore.MediaColumns.MIME_TYPE,"text/plain");values.put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS);values.put(MediaStore.MediaColumns.IS_PENDING,1);
                uri=resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);if(uri==null)throw new IOException();
                try(OutputStream output=resolver.openOutputStream(uri)){if(output==null)throw new IOException();output.write(report.getBytes(StandardCharsets.UTF_8));}
                ContentValues ready=new ContentValues();ready.put(MediaStore.MediaColumns.IS_PENDING,0);if(resolver.update(uri,ready,null,null)<=0)throw new IOException();
                notify(context,AppText.text("In Downloads gespeichert:\n")+name);
            }catch(Exception error){if(uri!=null)try{context.getContentResolver().delete(uri,null,null);}catch(Exception ignored){}notify(context,AppText.text("Der Bericht konnte nicht in Downloads gespeichert werden."));}
        });
    }
    static void saveDocument(Context context,Uri uri){
        if(uri==null)return;String report=context.getSharedPreferences("crash_report",0).getString("pending_export","");context.getSharedPreferences("crash_report",0).edit().remove("pending_export").apply();if(report.isEmpty()){notify(context,AppText.text("Bitte den gewünschten Bericht erneut auswählen."));return;}
        IO.execute(()->{try(OutputStream output=context.getContentResolver().openOutputStream(uri)){if(output==null)throw new IOException();output.write(report.getBytes(StandardCharsets.UTF_8));notify(context,DiagnosticData.text("Bericht gespeichert.","Report saved."));}catch(Exception error){notify(context,DiagnosticData.text("Der Bericht konnte nicht gespeichert werden.","The report could not be saved."));}});
    }
}
