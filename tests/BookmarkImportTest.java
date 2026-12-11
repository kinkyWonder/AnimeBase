package io.github.kinkywonder.animebase;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import io.github.kinkywonder.animebase.NativeLibrary.Entry;

public final class BookmarkImportTest {
    private static void check(boolean value,String what){if(!value)throw new AssertionError(what);}
    private static final class Clock implements BookmarkImport.Time{
        long ms;
        public long now(){return ms;}
        public void sleep(long duration){if(duration<=0)throw new AssertionError(); ms+=duration;}
    }
    private static AnixartCsv.Bookmark row(String russian,String original) {
        return new AnixartCsv.Bookmark(russian,original,0,false,false);
    }
    private static List<TitleMatch.Candidate<Entry>> candidates(String id,String name,String... aliases){
        return Collections.singletonList(new TitleMatch.Candidate<>(id,name,Arrays.asList(aliases),new Entry(id)));
    }

    public static void main(String[] args)throws Exception{
        translationsAndConflicts();
        continueAfterFailure();
        retryPartialBatch();
        rateLimit();
        System.out.println("Bookmark import core tests passed.");
    }

    private static void translationsAndConflicts()throws Exception{
        Clock clock=new Clock();
        List<String> sent=new ArrayList<>();
        BookmarkImport b=new BookmarkImport(queries->{
            List<List<TitleMatch.Candidate<Entry>>> response=new ArrayList<>();
            for(String q:queries){
                sent.add(q);
                switch(q){
                    case "Crossroad Season Two":
                        response.add(candidates("sequel","Crossroad Season Two")); break;
                    case "Перекрёсток":
                        response.add(candidates("first","Crossroad","Перекрёсток")); break;
                    case "Горное эхо":
                        response.add(candidates("mountain","Mountain Echo (US Title)","Yama no Kodama","Горное эхо")); break;
                    case "Эхо долины":
                        response.add(candidates("echo","Completely Different Romanization","Эхо долины")); break;
                    case "winter road":
                        response.add(candidates("road","Winter Road: Another Translation","Зимняя дорога")); break;
                    default: response.add(Collections.emptyList());
                }
            }
            return response;
        },clock);
        List<BookmarkImport.Row> rows=b.match(Arrays.asList(
            row("Перекрёсток","Crossroad Season Two"),row("Горное эхо","Yama no Kodama"),
            row("Эхо долины","Distant Echo"),row("","Winter Road: New Subtitle")), (i,n)->{});
        check(rows.get(0).chosen==null&&rows.get(0).options.size()==2,"conflict still manual");
        check(rows.get(1).chosen!=null&&rows.get(1).chosen.id.equals("mountain"),"Russian lookup recovers exact original alias");
        check(rows.get(2).chosen==null&&rows.get(2).options.size()==1,"Russian-only match still manual");
        check(rows.get(3).chosen==null&&rows.get(3).options.size()==1&&sent.contains("winter road"),"fallback prefix retrieval never auto-imports");
    }

    private static void continueAfterFailure()throws Exception{
        Clock clock=new Clock();
        List<Long> requestTimes=new ArrayList<>();
        BookmarkImport importer=new BookmarkImport(queries->{
            requestTimes.add(clock.now());
            if(requestTimes.size()<=2)throw new IOException("Provider status 503");
            return Collections.singletonList(candidates("found","Seventh Title"));
        },clock);
        List<AnixartCsv.Bookmark> data=new ArrayList<>();
        for(int i=1;i<=6;i++)data.add(row("","Entry "+i));
        data.add(row("","Seventh Title"));
        List<Integer> progress=new ArrayList<>();
        List<BookmarkImport.Row> rows=importer.match(data,(i,n)->progress.add(i));
        check(rows.get(0).networkError&&rows.get(0).chosen==null,"persistent failure marked per row");
        check(!rows.get(6).networkError&&rows.get(6).chosen!=null,"next batch not skipped");
        check(progress.equals(Arrays.asList(6,7)),"progress continues");
        check(requestTimes.size()==3&&requestTimes.get(1)-requestTimes.get(0)>=2200L
            &&requestTimes.get(2)-requestTimes.get(1)>=1050L,"backoff and normal pacing");
    }

    private static void retryPartialBatch()throws Exception{
        Clock clock=new Clock();
        List<List<String>> requested=new ArrayList<>();
        BookmarkImport importer=new BookmarkImport(queries->{
            requested.add(new ArrayList<>(queries));
            if(requested.size()==1)return Arrays.asList(candidates("both","First Title"),null);
            return Collections.singletonList(candidates("second","Second Title"));
        },clock);
        List<BookmarkImport.Row> rows=importer.match(Arrays.asList(
            row("","First Title"),row("","Second Title")),(i,n)->{});
        check(rows.get(0).chosen!=null&&rows.get(1).chosen!=null,"keep and recover partial batch");
        check(requested.size()==2&&requested.get(1).equals(Collections.singletonList("Second Title")),"only missing query retried");
    }

    private static void rateLimit()throws Exception{
        Clock clock=new Clock();
        List<Long> requestTimes=new ArrayList<>();
        BookmarkImport importer=new BookmarkImport(queries->{
            requestTimes.add(clock.now());
            if(requestTimes.size()==1)throw new IOException("Provider status 429");
            return Collections.singletonList(candidates("42","Retry Title"));
        },clock);
        check(importer.match(Collections.singletonList(row("","Retry Title")),(i,n)->{}).get(0).chosen!=null,
            "429 recovery");
        check(requestTimes.get(1)-requestTimes.get(0)>=60_000L,"429 rate limit cooldown");
    }
}
