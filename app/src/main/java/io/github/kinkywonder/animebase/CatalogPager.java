package io.github.kinkywonder.animebase;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** A provider page can be full even when local filters hide every row. */
final class CatalogPager {
    static final int MAX_PAGE=250;
    // Don't scan an entire catalog on a narrow or impossible query.
    private static final int MAX_LOOKAHEAD=3;
    private CatalogPager(){}
    interface Source<T>{Batch<T> get(int page)throws IOException;}
    static final class Batch<T>{
        final List<T> visible;final int rawCount;
        Batch(List<T> visible,int rawCount){this.visible=visible;this.rawCount=rawCount;}
    }
    static final class Result<T>{
        final List<T> visible=new ArrayList<>();
        int lastPage;boolean hasMore,failed;
        Result(int cursor){lastPage=cursor;hasMore=cursor<MAX_PAGE;}
    }
    static <T> Result<T> load(int cursor,int pageSize,Source<T> source){
        Result<T> out=new Result<>(cursor);
        for(int count=0;count<MAX_LOOKAHEAD&&out.hasMore;count++){
            if(Thread.currentThread().isInterrupted()){out.failed=true;return out;}
            Batch<T> page;
            try{page=source.get(out.lastPage+1);}
            catch(IOException|RuntimeException unavailable){
                // Failed page did not advance: retry resumes exactly here.
                out.failed=true;return out;
            }
            out.lastPage++;
            out.visible.addAll(page.visible);
            out.hasMore=page.rawCount>=pageSize&&out.lastPage<MAX_PAGE;
            if(!out.visible.isEmpty())return out;
        }
        return out;
    }
}
