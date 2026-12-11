package io.github.kinkywonder.animebase;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.kinkywonder.animebase.NativeLibrary.Entry;

final class BookmarkImport {
    private static final int BATCH=6;
    private static final long PAUSE_MS=1050;
    private static final long RETRY_MS=2200;
    private static final long RATE_LIMIT_MS=65_000;

    interface Progress { void report(int checked,int total); }
    interface Lookup { List<List<TitleMatch.Candidate<Entry>>> search(List<String> terms)throws IOException; }
    interface Time { long now(); void sleep(long millis)throws InterruptedException; }

    static final class Row {
        final AnixartCsv.Bookmark bookmark;
        List<Entry> options=Collections.emptyList();
        Entry chosen;
        boolean networkError;
        private final List<TitleMatch.Candidate<Entry>> candidates=new ArrayList<>();
        private boolean corroborated;
        Row(AnixartCsv.Bookmark bookmark) { this.bookmark=bookmark; }
    }

    private final Lookup lookup;
    private final Time time;
    private long nextRequest;

    BookmarkImport(NativeLibrary repo){
        final String host=repo.host;
        final boolean allowAdult=repo.adultEnabled;
        lookup=terms->repo.bookmarkCandidates(host,terms,allowAdult);
        time=new Time(){
            public long now(){return System.nanoTime()/1_000_000L;}
            public void sleep(long millis)throws InterruptedException{Thread.sleep(millis);}
        };
        nextRequest=time.now();
    }

    BookmarkImport(Lookup lookup,Time time){
        this.lookup=lookup; this.time=time; nextRequest=time.now();
    }

    List<Row> match(List<AnixartCsv.Bookmark> bookmarks,Progress progress)throws InterruptedException {
        List<Row> result=new ArrayList<>();
        for(int start=0;start<bookmarks.size();start+=BATCH){
            checkInterrupted();
            int end=Math.min(start+BATCH,bookmarks.size());
            List<Row> rows=new ArrayList<>();
            for(AnixartCsv.Bookmark b:bookmarks.subList(start,end))rows.add(new Row(b));

            Map<String,List<Row>> first=new LinkedHashMap<>();
            Map<Row,List<String>> requested=new LinkedHashMap<>();
            for(Row r:rows)if(r.bookmark.list>=0){
                requested.put(r,new ArrayList<>());
                add(first,requested,r,r.bookmark.original.isEmpty()?r.bookmark.russian:r.bookmark.original);
            }
            stage(first);
            Map<String,List<Row>> russian=new LinkedHashMap<>();
            for(Row r:requested.keySet())if(!r.corroborated)
                add(russian,requested,r,r.bookmark.russian);
            stage(russian);

            Map<String,List<Row>> alternate=new LinkedHashMap<>();
            for(Row r:requested.keySet())if(r.chosen==null){
                // Changing the search terms broadens retrieval only. Rank always uses both
                // complete CSV titles, so a stripped season or subtitle cannot auto-match.
                alternate(alternate,requested,r,r.bookmark.original);
                alternate(alternate,requested,r,r.bookmark.russian);
            }
            stage(alternate);

            for(Row r:rows){
                if(r.chosen!=null)r.networkError=false;
                r.candidates.clear();
            }
            result.addAll(rows);
            progress.report(end,bookmarks.size());
        }
        return result;
    }

    private static void alternate(Map<String,List<Row>> queries,Map<Row,List<String>> requested,Row r,String title){
        String cleaned=TitleMatch.lookupForm(title);
        if(!cleaned.isEmpty())add(queries,requested,r,cleaned);
        String prefix=TitleMatch.lookupPrefix(title);
        if(!prefix.isEmpty())add(queries,requested,r,prefix);
    }

    private static void add(Map<String,List<Row>> queries,Map<Row,List<String>> requested,Row row,String query){
        query=query.trim();
        if(query.isEmpty())return;
        String key=query.toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");
        List<String> previous=requested.get(row);
        if(previous.contains(key))return;
        previous.add(key);
        queries.computeIfAbsent(query,value->new ArrayList<>()).add(row);
    }

    private void stage(Map<String,List<Row>> pending)throws InterruptedException{
        List<String> queries=new ArrayList<>(pending.keySet());
        for(int start=0;start<queries.size();start+=BATCH){
            List<String> group=queries.subList(start,Math.min(start+BATCH,queries.size()));
            List<List<TitleMatch.Candidate<Entry>>> found;
            try{found=batch(group);}
            catch(IOException unavailable){found=Collections.nCopies(group.size(),null);}
            for(int i=0;i<group.size();i++){
                List<TitleMatch.Candidate<Entry>> candidates=found.get(i);
                for(Row row:pending.get(group.get(i))){
                    if(candidates==null)row.networkError=true;
                    else{row.candidates.addAll(candidates);rank(row);}
                }
            }
        }
    }

    List<Entry> search(String query)throws IOException,InterruptedException {
        String raw=query.trim();
        if(raw.isEmpty())return Collections.emptyList();
        List<TitleMatch.Candidate<Entry>> candidates=batch(Collections.singletonList(raw)).get(0);
        if(candidates==null)throw new IOException("Шикимори не вернул результаты поиска");
        if(candidates.isEmpty()){
            List<String> alternate=new ArrayList<>();
            String simple=TitleMatch.lookupForm(raw),prefix=TitleMatch.lookupPrefix(raw);
            if(!simple.isEmpty()&&!simple.equalsIgnoreCase(raw))alternate.add(simple);
            if(!prefix.isEmpty()&&!prefix.equalsIgnoreCase(raw)&&!alternate.contains(prefix))alternate.add(prefix);
            candidates=new ArrayList<>();
            if(!alternate.isEmpty())for(List<TitleMatch.Candidate<Entry>> result:batch(alternate))
                if(result!=null)candidates.addAll(result);
        }
        Map<String,Entry> unique=new LinkedHashMap<>();
        for(TitleMatch.Candidate<Entry> c:candidates)unique.putIfAbsent(c.id,c.item);
        return new ArrayList<>(unique.values());
    }

    private List<List<TitleMatch.Candidate<Entry>>> batch(List<String> terms)throws IOException,InterruptedException{
        List<List<TitleMatch.Candidate<Entry>>> out=new ArrayList<>(Collections.nCopies(terms.size(),null));
        List<Integer> missing=new ArrayList<>();
        for(int i=0;i<terms.size();i++)missing.add(i);
        IOException firstFailure=null;
        for(int attempt=0;attempt<2&&!missing.isEmpty();attempt++){
            List<String> request=new ArrayList<>();
            for(Integer i:missing)request.add(terms.get(i));
            List<List<TitleMatch.Candidate<Entry>>> response;
            try{response=call(request);}
            catch(IOException failure){
                firstFailure=failure;
                if(!retryable(failure))break;
                if(attempt==0)nextRequest=Math.max(nextRequest,time.now()+retryDelay(failure));
                continue;
            }
            List<Integer> nextMissing=new ArrayList<>();
            for(int i=0;i<missing.size();i++){
                List<TitleMatch.Candidate<Entry>> item=i<response.size()?response.get(i):null;
                if(item==null)nextMissing.add(missing.get(i));
                else out.set(missing.get(i),item);
            }
            missing=nextMissing;
            if(attempt==0&&!missing.isEmpty())nextRequest=Math.max(nextRequest,time.now()+RETRY_MS);
        }
        if(missing.size()==terms.size()&&firstFailure!=null)throw firstFailure;
        return out;
    }

    private List<List<TitleMatch.Candidate<Entry>>> call(List<String> terms)throws IOException,InterruptedException{
        long wait=nextRequest-time.now();
        if(wait>0)time.sleep(wait);
        checkInterrupted();
        nextRequest=time.now()+PAUSE_MS;
        try{return lookup.search(terms);}
        catch(IOException error){
            if(isRateLimited(error))nextRequest=Math.max(nextRequest,time.now()+RATE_LIMIT_MS);
            throw error;
        }
    }

    private static boolean isRateLimited(IOException error){return "Provider status 429".equals(error.getMessage());}
    private static long retryDelay(IOException error){return isRateLimited(error)?RATE_LIMIT_MS:RETRY_MS;}
    private static boolean retryable(IOException error){
        String message=error.getMessage();
        return message==null||!message.matches("Provider status 4(?!08|29)[0-9]{2}");
    }
    private static void checkInterrupted()throws InterruptedException {
        if(Thread.currentThread().isInterrupted())throw new InterruptedException();
    }

    private static void rank(Row row,List<TitleMatch.Candidate<Entry>> entries){
        TitleMatch.Match<Entry> m=TitleMatch.find(row.bookmark.original,row.bookmark.russian,entries);
        row.options=m.suggestions;row.chosen=m.exact;row.corroborated=m.corroborated;
    }
    private static void rank(Row row){rank(row,row.candidates);}
}
