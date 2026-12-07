package io.github.kinkywonder.animebase;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.UUID;

/** Exposes only a random, read-only export URI after Android's temporary grant. */
public final class ExportShareProvider extends ContentProvider {
    private static File dir(Context context){return new File(context.getCacheDir(),"export-shares");}
    @Override public boolean onCreate(){return true;}
    static Uri prepare(Context context,byte[] bytes,String ext)throws IOException{
        if(!"csv".equals(ext)&&!"jsonl".equals(ext))throw new IOException("Invalid format");
        File dir=dir(context);if(!dir.mkdirs()&&!dir.isDirectory())throw new IOException("No cache");
        File[] items=dir.listFiles();if(items!=null)for(File f:items)
            if(f.lastModified()<System.currentTimeMillis()-24L*60*60*1000)f.delete();
        String key=UUID.randomUUID().toString();
        File file=new File(dir,key+"."+ext);
        try(FileOutputStream writer=new FileOutputStream(file)){writer.write(bytes);}
        return new Uri.Builder().scheme("content").authority(context.getPackageName()+".share")
            .appendPath(key).appendPath("anime-library."+ext).build();
    }
    private File resolve(Uri uri)throws FileNotFoundException{
        List<String> bits=uri.getPathSegments();
        Context context=getContext();
        if(context==null||bits.size()!=2||!"content".equals(uri.getScheme())||
           !uri.getAuthority().equals(context.getPackageName()+".share")||
           !bits.get(0).matches("[a-f0-9-]{36}")||
           !bits.get(1).matches("anime-library\\.(csv|jsonl)"))throw new FileNotFoundException();
        File file=new File(dir(context),bits.get(0)+bits.get(1).substring("anime-library".length()));
        if(!file.isFile())throw new FileNotFoundException();
        return file;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        if(!"r".equals(mode))throw new FileNotFoundException();
        return ParcelFileDescriptor.open(resolve(uri),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public String getType(Uri uri){
        try{resolve(uri);return uri.toString().endsWith(".csv")?"text/csv":"application/x-ndjson";}
        catch(FileNotFoundException e){return null;}
    }
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort){
        File file;
        try{file=resolve(uri);}catch(FileNotFoundException e){return null;}
        String[] columns=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
        MatrixCursor out=new MatrixCursor(columns,1);
        MatrixCursor.RowBuilder row=out.newRow();
        for(String c:columns)row.add(OpenableColumns.DISPLAY_NAME.equals(c)?uri.getLastPathSegment():OpenableColumns.SIZE.equals(c)?file.length():null);
        return out;
    }
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String f,String[] a){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String f,String[] a){throw new UnsupportedOperationException();}
}
