package de.stellantisapp;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;

/** Serves only a user-selected private TXT report through an exact, temporary read grant. */
public final class ReportFileProvider extends ContentProvider {
    @Override public boolean onCreate(){return true;}
    private File file(Uri uri){
        java.util.List<String> parts=uri.getPathSegments();
        if(parts.size()!=2||!"reports".equals(parts.get(0))||!parts.get(1).matches("FahrzeugCockpit-(?:Fehlerbericht|Diagnosebericht|Betriebsprotokoll)-[0-9-]+\\.txt"))throw new IllegalArgumentException(AppText.text("Unbekannte Berichtsdatei."));
        return new File(new File(getContext().getCacheDir(),"crash-reports"),parts.get(1));
    }
    @Override public String getType(Uri uri){file(uri);return "text/plain";}
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String order){
        File report=file(uri);String[] columns=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
        MatrixCursor cursor=new MatrixCursor(columns);Object[] row=new Object[columns.length];
        for(int i=0;i<columns.length;i++){if(OpenableColumns.DISPLAY_NAME.equals(columns[i]))row[i]=report.getName();else if(OpenableColumns.SIZE.equals(columns[i]))row[i]=report.length();}
        cursor.addRow(row);return cursor;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        if(!"r".equals(mode))throw new SecurityException(AppText.text("Berichte können nur gelesen werden."));
        return ParcelFileDescriptor.open(file(uri),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
    @Override public int update(Uri uri,ContentValues values,String where,String[] args){throw new UnsupportedOperationException();}
    @Override public int delete(Uri uri,String where,String[] args){throw new UnsupportedOperationException();}
}
