package de.stellantisapp;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

/** Only the checked APK is exposed, read-only, with an explicit temporary installer grant. */
public final class UpdateFileProvider extends ContentProvider {
    static final String MIME="application/vnd.android.package-archive";
    static File apk(Context context){return new File(new File(context.getCacheDir(),"updates"),"FahrzeugCockpit.apk");}
    static Uri uri(Context context){return new Uri.Builder().scheme("content").authority(context.getPackageName()+".updates").appendPath("FahrzeugCockpit.apk").build();}
    private File checked(Uri uri){if(!uri(getContext()).equals(uri))throw new IllegalArgumentException("Unknown update file");return apk(getContext());}
    @Override public boolean onCreate(){return true;}
    @Override public String getType(Uri uri){checked(uri);return MIME;}
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String order){
        File file=checked(uri);String[] columns=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
        MatrixCursor result=new MatrixCursor(columns);Object[] row=new Object[columns.length];
        for(int i=0;i<columns.length;i++){if(OpenableColumns.DISPLAY_NAME.equals(columns[i]))row[i]=file.getName();else if(OpenableColumns.SIZE.equals(columns[i]))row[i]=file.length();}result.addRow(row);return result;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{if(!"r".equals(mode))throw new SecurityException("Read only");return ParcelFileDescriptor.open(checked(uri),ParcelFileDescriptor.MODE_READ_ONLY);}
    @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
    @Override public int update(Uri uri,ContentValues values,String selection,String[] args){throw new UnsupportedOperationException();}
    @Override public int delete(Uri uri,String selection,String[] args){throw new UnsupportedOperationException();}
}
