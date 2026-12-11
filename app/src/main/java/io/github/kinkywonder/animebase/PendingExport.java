package io.github.kinkywonder.animebase;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.UUID;

/**
 * Stages the exact UTF-8 bytes selected by the user before leaving for Android's
 * document picker. Only the opaque handle belongs in Activity saved state.
 */
final class PendingExport {
    static final int MAX_BYTES=8_000_000;
    private static final long ORPHAN_AGE=2L*24*60*60*1000;
    private final File dir;

    PendingExport(File privateRoot){dir=new File(privateRoot,"pending-exports-v1");}
    String prepare(byte[] bytes)throws IOException{
        if(bytes==null||bytes.length==0||bytes.length>MAX_BYTES)throw new IOException("Invalid export size");
        if(!dir.isDirectory()&&!dir.mkdirs()&&!dir.isDirectory())throw new IOException("Export directory unavailable");
        String id=UUID.randomUUID().toString();
        File file=file(id);
        boolean ready=false;
        try{
            try(FileOutputStream out=new FileOutputStream(file)){out.write(bytes);}
            ready=true;return id;
        }finally{if(!ready)file.delete();}
    }
    void copyTo(String id,OutputStream out)throws IOException{
        File file=file(id);
        if(out==null||file==null||!file.isFile())throw new FileNotFoundException("Missing export");
        long count=file.length();
        if(count<=0||count>MAX_BYTES)throw new IOException("Invalid export size");
        try(FileInputStream in=new FileInputStream(file)){
            byte[] buf=new byte[16*1024];long copied=0;int n;
            while((n=in.read(buf))!=-1){copied+=n;if(copied>count)throw new IOException("Changed export");out.write(buf,0,n);}
            if(copied!=count)throw new IOException("Incomplete export");
        }
    }
    boolean exists(String id){File f=file(id);return f!=null&&f.isFile()&&f.length()>0&&f.length()<=MAX_BYTES;}
    void discard(String id){File f=file(id);if(f!=null)f.delete();}
    void prune(String active){
        File[] files=dir.listFiles();if(files==null)return;
        long before=System.currentTimeMillis()-ORPHAN_AGE;
        for(File f:files)if(!f.getName().equals(active)&&file(f.getName())!=null&&f.lastModified()<before)f.delete();
    }
    private File file(String id){
        return id!=null&&id.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")?new File(dir,id):null;
    }
}
