package io.github.kinkywonder.animebase;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.kinkywonder.animebase.NativeLibrary.Entry;

final class BookmarkImport {
    private static final int BATCH=6;
    private static final int PAUSE_MS=850; // No more than 71 calls/minute during a large import.

    interface Progress {
        void report(int checked,int total);
    }

    static final class Row {
        final AnixartCsv.Bookmark bookmark;
        List<Entry> options=Collections.emptyList();
        Entry chosen;
        boolean networkError;
        Row(AnixartCsv.Bookmark bookmark) { this.bookmark=bookmark; }
    }

    private final NativeLibrary repo;
    private final String host;
    private final boolean allowAdult;
    private long nextRequest;

    BookmarkImport(NativeLibrary repo){
        this.repo=repo;host=repo.host;allowAdult=repo.adultEnabled;
    }

    List<Row> match(List<AnixartCsv.Bookmark> bookmarks,Progress progress)throws InterruptedException {
        List<Row> result=new ArrayList<>();
        int count=0;
        boolean offline=false;
        for(int start=0;start<bookmarks.size();start+=BATCH){
            if(Thread.interrupted())throw new InterruptedException();
            int end=Math.min(start+BATCH,bookmarks.size());
            List<Row> rows=new ArrayList<>();
            for(AnixartCsv.Bookmark b:bookmarks.subList(start,end))rows.add(new Row(b));
            List<Row> searches=new ArrayList<>(), fallback=new ArrayList<>();
            List<String> queries=new ArrayList<>();
            for(Row r:rows)if(r.bookmark.list>=0){
                searches.add(r);queries.add(r.bookmark.original.isEmpty()?r.bookmark.russian:r.bookmark.original);
            }
            if(!offline&&!queries.isEmpty()){
                try{
                    List<List<TitleMatch.Candidate<Entry>>> found=batch(queries);
                    List<String> fallbackQueries=new ArrayList<>();
                    for(int i=0;i<searches.size();i++){
                        Row r=searches.get(i);rank(r,found.get(i));
                        if(r.chosen==null&&!r.bookmark.russian.isEmpty()&&!r.bookmark.original.isEmpty()
                                &&!TitleMatch.normalize(r.bookmark.russian).equals(TitleMatch.normalize(r.bookmark.original))){
                            fallback.add(r);fallbackQueries.add(r.bookmark.russian);
                        }
                    }
                    if(!fallback.isEmpty()){
                        List<List<TitleMatch.Candidate<Entry>>> extra=batch(fallbackQueries);
                        for(int i=0;i<fallback.size();i++){
                            Row r=fallback.get(i);int index=searches.indexOf(r);
                            List<TitleMatch.Candidate<Entry>> combined=new ArrayList<>(found.get(index));
                            combined.addAll(extra.get(i));rank(r,combined);
                        }
                    }
                }catch(IOException unavailable){offline=true;}
            }
            if(offline)for(Row row:rows)row.networkError=row.bookmark.list>=0&&row.chosen==null;
            result.addAll(rows);count+=rows.size();progress.report(count,bookmarks.size());
        }
        return result;
    }

    List<Entry> search(String query)throws IOException,InterruptedException {
        List<Entry> result=new ArrayList<>();
        for(TitleMatch.Candidate<Entry> c:batch(Collections.singletonList(query)).get(0))result.add(c.item);
        return result;
    }

    private List<List<TitleMatch.Candidate<Entry>>> batch(List<String> terms)throws IOException,InterruptedException{
        long wait=nextRequest-android.os.SystemClock.elapsedRealtime();
        if(wait>0)Thread.sleep(wait);
        if(Thread.interrupted())throw new InterruptedException();
        nextRequest=android.os.SystemClock.elapsedRealtime()+PAUSE_MS;
        return repo.bookmarkCandidates(host,terms,allowAdult);
    }

    private static void rank(Row row,List<TitleMatch.Candidate<Entry>> entries){
        TitleMatch.Match<Entry> m=TitleMatch.find(row.bookmark.original,row.bookmark.russian,entries);
        row.options=m.suggestions;row.chosen=m.exact;
    }
}
