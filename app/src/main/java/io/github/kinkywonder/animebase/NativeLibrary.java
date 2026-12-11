package io.github.kinkywonder.animebase;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class NativeLibrary {
    public static final String DEFAULT_HOST="shikimori.io";
    public static final String[] DEFAULT_LABELS={"Просмотрено","В планах","Отложено","Брошено"};
    public static final int PAGE_SIZE=Provider.LIMIT;
    public String[] labels=DEFAULT_LABELS.clone();
    public volatile String host=DEFAULT_HOST,theme="dark",size="normal";
    public volatile int scale=10,minYear=0;
    public volatile int[] priorities=RatingMath.defaults();
    public volatile boolean review=true,adultEnabled=false,coverRight=false,hideOna=true;
    public volatile int lastRawCount=0;
    private final ThreadLocal<Integer> pageRawCount=new ThreadLocal<>();
    /** Call on the same worker immediately after search; independent of overlapping searches. */
    public int currentPageRawCount(){Integer n=pageRawCount.get();return n==null?0:n;}
    private void setPageRawCount(int count){pageRawCount.set(count);lastRawCount=count;}
    public final List<String> collectionNames=new ArrayList<>();

    private final SharedPreferences preferences;
    private final Provider provider;
    private final Map<String,Entry> data=new LinkedHashMap<>();
    private Map<String,String> genreCache;
    private String genreHost;
    private volatile String unsupportedCatalogFiltersHost;

    public NativeLibrary(Context context){
        preferences=context.getSharedPreferences("native-library-1",Context.MODE_PRIVATE);
        provider=new Provider(context.getCacheDir());
        try {
            JSONObject s=new JSONObject(preferences.getString("settings","{}"));
            host=Provider.providerHost(str(s,"host"));
            String t=str(s,"theme"), z=str(s,"size");
            theme=("light".equals(t)||"amoled".equals(t))?t:"dark";
            size=("small".equals(z)||"large".equals(z))?z:"normal";
            scale=s.optInt("scale",10)==5?5:10;
            review=s.optBoolean("review",true);
            int[] order=intArray(s.optJSONArray("priorities"));
            if(RatingMath.validOrder(order))priorities=order;
            adultEnabled=s.optBoolean("adultEnabled");
            coverRight=s.optBoolean("coverRight");
            hideOna=s.optBoolean("hideOna",true);
            minYear=CatalogFilters.year(str(s,"minYear"));
            JSONArray ll=s.optJSONArray("labels");
            if(ll!=null)for(int i=0;i<4;i++){String v=ll.optString(i,"").trim(); if(!v.isEmpty()) labels[i]=v;}
            collectionNames.addAll(strings(s.optJSONArray("collections")));
        } catch(JSONException ignored) { /* Default only this settings record. */ }
        try {
            JSONArray a=new JSONArray(preferences.getString("entries","[]"));
            for(int i=0;i<a.length();i++){
                JSONObject o=a.optJSONObject(i);
                if(o!=null){Entry e=readEntry(o);if(!e.key.isEmpty())data.put(e.key,e);}
            }
        } catch(JSONException ignored) { /* Ignore only an unreadable stored record. */ }
    }

    public static final class Entry {
        public String key="",id="",title="",original="",poster="",year="",kind="",status="",description="",ratingCode="";
        public String liked,disliked,watched="",alias="";
        public int episodes,duration,score=-1,scale=10,list=-1,aspectScale=10;
        public int[] aspects=RatingMath.empty();
        public boolean hidden,adult;
        public long addedAt;
        public List<String> genres=new ArrayList<>(),personal=new ArrayList<>(),collections=new ArrayList<>();
        public List<Entry> related=new ArrayList<>();
        public String name(){return alias==null||alias.trim().isEmpty()?title:alias;}
    }

    double overall(Entry entry){
        double detailed=RatingMath.weighted(entry.aspects,entry.aspectScale,priorities);
        return detailed<0?entry.score:detailed;
    }
    int ratingScale(Entry entry){
        return RatingMath.complete(entry.aspects,entry.aspectScale)?entry.aspectScale:entry.scale;
    }
    String ratingLabel(Entry e){return RatingMath.label(overall(e),ratingScale(e));}

    public synchronized List<Entry> entries(){
        List<Entry> out=new ArrayList<>();
        for(Entry e:data.values())out.add(copy(e));
        return out;
    }
    public synchronized Entry find(String key){
        Entry e=data.get(key);
        if(e==null)e=data.get("shiki:"+key);
        return e==null?null:copy(e);
    }
    public synchronized boolean isHidden(String key){Entry e=find(key);return e!=null&&e.hidden;}
    /** Presentation filter only; saved titles remain available to exports and can be shown again. */
    public synchronized boolean isVisible(Entry e){
        if(e==null||e.hidden||(!adultEnabled&&e.adult)||!CatalogFilters.accepts(e.kind,e.year,hideOna,minYear))return false;
        Entry saved=data.get(e.key);
        return saved==null||!saved.hidden;
    }
    public boolean visible(Entry e){return isVisible(e);}

    public synchronized void setHidden(Entry e,boolean hidden){e.hidden=hidden;save(e);}
    public synchronized void save(Entry e){
        if(e==null)return;
        if(e.key==null||e.key.isEmpty())e.key="shiki:"+e.id;
        if(e.id==null||e.id.isEmpty())return;
        if(e.list>=0&&e.addedAt==0)e.addedAt=System.currentTimeMillis();
        data.put(e.key,copy(e));
        persist();
    }
    private void persist(){
        JSONArray a=new JSONArray(); for(Entry e:data.values())a.put(entryJson(e,true));
        preferences.edit().putString("entries",a.toString()).apply();
    }

    public synchronized void saveSettings(){
        JSONObject s=new JSONObject();
        put(s,"host",Provider.providerHost(host));put(s,"theme",theme);put(s,"size",size);
        put(s,"scale",scale==5?5:10);put(s,"review",review);put(s,"adultEnabled",adultEnabled);
        put(s,"coverRight",coverRight);put(s,"hideOna",hideOna);put(s,"labels",new JSONArray(java.util.Arrays.asList(labels)));
        put(s,"collections",new JSONArray(collectionNames));put(s,"minYear",minYear);put(s,"priorities",jsonInts(priorities));
        preferences.edit().putString("settings",s.toString()).apply();
    }

    public synchronized List<String> collectionNames(){
        LinkedHashSet<String> names=new LinkedHashSet<>(collectionNames);
        for(Entry e:data.values())names.addAll(e.collections);
        return new ArrayList<>(names);
    }
    public synchronized List<String> personalNames(){
        LinkedHashSet<String> names=new LinkedHashSet<>();
        for(Entry e:data.values())names.addAll(e.personal);
        return new ArrayList<>(names);
    }
    public synchronized void addCollection(String value){
        String n=cleanName(value);if(!n.isEmpty()&&!collectionNames.contains(n)){collectionNames.add(n);saveSettings();}
    }
    public synchronized void renameCollection(String before,String after){
        String n=cleanName(after);if(n.isEmpty()||n.equals(before))return;
        collectionNames.remove(before);if(!collectionNames.contains(n))collectionNames.add(n);
        for(Entry e:data.values())if(e.collections.remove(before)&&!e.collections.contains(n))e.collections.add(n);
        persist();saveSettings();
    }
    public synchronized void deleteCollection(String n){
        collectionNames.remove(n);for(Entry e:data.values())e.collections.remove(n);
        persist();saveSettings();
    }

    public List<Entry> search(String status,String query,String year,String kind,String genre,int page,boolean adultOnly)throws IOException{
        if(page>250||(adultOnly&&!adultEnabled)||CatalogFilters.older(year,minYear)){
            setPageRawCount(0);return new ArrayList<>();
        }
        final String requestHost=host;
        final boolean exclusion=hideOna;
        final String requestedKind=exclusion&&"ona".equalsIgnoreCase(kind)?null:kind;
        final int floor=minYear;
        boolean enhanced=(exclusion&&empty(requestedKind))||(floor>0&&empty(year));
        boolean pushFilters=enhanced&&!requestHost.equals(unsupportedCatalogFiltersHost);
        JSONArray a;
        try{
            a=remoteList(catalogUri(requestHost,status,query,year,requestedKind,genre,page,adultOnly,pushFilters&&exclusion,
                pushFilters?floor:0));
        }catch(Provider.InvalidQuery invalid){
            if(!pushFilters)throw invalid;
            a=remoteList(catalogUri(requestHost,status,query,year,requestedKind,genre,page,adultOnly,false,0));
            unsupportedCatalogFiltersHost=requestHost;
        }
        List<Entry> out=new ArrayList<>();
        for(int i=0;i<a.length();i++){
            JSONObject o=a.optJSONObject(i);
            if(o==null)continue;
            Entry e=merge(person(o));
            if(!e.id.isEmpty()&&isVisible(e)&&e.adult==adultOnly)out.add(e);
        }
        setPageRawCount(a.length());
        return out;
    }
    private static Uri catalogUri(String host,String status,String query,String year,String kind,String genre,int page,
            boolean adultOnly,boolean excludeOna,int minYear){
        Uri.Builder u=new Uri.Builder().scheme("https").authority("catalog.local").path("/catalog").appendQueryParameter("host",host);
        add(u,"status",status);add(u,"q",query);add(u,"year",year);add(u,"kind",kind);add(u,"genre",genre);
        u.appendQueryParameter("page",Integer.toString(Math.max(1,page)));
        if(adultOnly)u.appendQueryParameter("adult","rx");
        if(excludeOna)u.appendQueryParameter("exclude_ona","1");
        if(minYear>0)u.appendQueryParameter("min_year",Integer.toString(minYear));
        return u.build();
    }
    List<List<TitleMatch.Candidate<Entry>>> bookmarkCandidates(String host,List<String> queries,
            boolean allowAdult)throws IOException {
        try {
            JSONObject envelope=new JSONObject(new String(provider.bookmarkSearch(host,queries,allowAdult),StandardCharsets.UTF_8));
            JSONObject payload=envelope.optJSONObject("data");
            if(payload==null)throw new IOException("Шикимори не вернул результаты поиска");
            List<List<TitleMatch.Candidate<Entry>>> groups=new ArrayList<>();
            for(int i=0;i<queries.size();i++){
                JSONArray rows=payload.optJSONArray("q"+i);
                if(rows==null)throw new IOException("Шикимори не вернул часть результатов поиска");
                List<TitleMatch.Candidate<Entry>> candidates=new ArrayList<>();
                for(int j=0;j<rows.length();j++){
                    JSONObject node=rows.optJSONObject(j);
                    if(node==null)continue;
                    Entry entry=person(node);
                    if(entry.id.isEmpty()||(entry.adult&&!allowAdult))continue;
                    List<String> names=strings(node.optJSONArray("synonyms"));
                    names.add(str(node,"japanese"));names.add(str(node,"english"));names.add(str(node,"russian"));
                    candidates.add(new TitleMatch.Candidate<>(entry.id,str(node,"name"),names,entry));
                }
                groups.add(candidates);
            }
            return groups;
        }catch(JSONException bad){throw new IOException("Некорректный ответ Шикимори",bad);}
    }

    synchronized int[] importBookmarks(List<BookmarkImport.Row> rows){
        int added=0,existing=0,skipped=0;
        for(BookmarkImport.Row row:rows){
            Entry e=row.chosen;
            if(e==null||e.id.isEmpty()||row.bookmark.list<0){skipped++;continue;}
            if(e.adult&&!adultEnabled){skipped++;continue;}
            Entry saved=data.get(e.key);
            if(saved!=null&&(saved.list>=0||saved.hidden)){existing++;continue;}
            Entry pending=merge(e);
            pending.list=row.bookmark.list;
            if(pending.addedAt==0)pending.addedAt=System.currentTimeMillis();
            if(row.bookmark.favorite&&!pending.collections.contains(AnixartCsv.FAVORITES))
                pending.collections.add(AnixartCsv.FAVORITES);
            if(row.bookmark.watching&&!pending.collections.contains("Смотрю"))pending.collections.add("Смотрю");
            data.put(pending.key,copy(pending));added++;
        }
        if(added>0)persist();
        return new int[]{added,existing,skipped};
    }

    public Entry details(Entry prior)throws IOException{
        JSONArray a=remoteList(request("/details").appendQueryParameter("id",prior.id).build());
        if(a.length()==0||a.optJSONObject(0)==null)return visibleDetails(prior);
        JSONObject node=a.optJSONObject(0);
        Entry fresh=person(node);
        copyPersonal(prior,fresh);
        JSONArray related=node.optJSONArray("related");
        if(related!=null)for(int j=0;j<related.length();j++){
            JSONObject obj=related.optJSONObject(j);
            JSONObject anime=obj==null?null:obj.optJSONObject("anime");
            if(anime==null)continue;
            Entry e=merge(person(anime));
            if(!e.id.isEmpty()&&!e.key.equals(fresh.key))fresh.related.add(e);
        }
        // The details response is authoritative for relations, including an empty list.
        List<Entry> relations=fresh.related;
        synchronized(this){
            fresh=merge(fresh);
            fresh.related=relations;
            if(data.containsKey(fresh.key)){data.put(fresh.key,copy(fresh));persist();}
        }
        return visibleDetails(fresh);
    }
    private Entry visibleDetails(Entry entry){
        Entry n=copy(entry);n.related.removeIf(v->!isVisible(v));return n;
    }
    public boolean testHost(String candidate)throws IOException{
        if(!DEFAULT_HOST.equals(candidate)&&!"shikimori.one".equals(candidate))return false;
        Uri check=new Uri.Builder().scheme("https").authority("catalog.local").path("/catalog")
            .appendQueryParameter("host",candidate).appendQueryParameter("status","ongoing").build();
        return remoteList(check).length()>0;
    }
    public Map<String,String> genres()throws IOException{
        String expectedHost=host;
        synchronized(this){if(genreCache!=null&&expectedHost.equals(genreHost))return new LinkedHashMap<>(genreCache);}
        try{
            JSONArray a=new JSONArray(new String(provider.data(request("/genres").build()),StandardCharsets.UTF_8));
            Map<String,String> out=new LinkedHashMap<>();
            for(int j=0;j<a.length();j++){
                JSONObject o=a.optJSONObject(j);if(o==null)continue;
                String type=str(o,"entry_type");
                if(!type.isEmpty()&&!"anime".equalsIgnoreCase(type))continue;
                String id=str(o,"id"),name=first(str(o,"russian"),str(o,"name"));
                if(!id.isEmpty()&&!name.isEmpty())out.put(id,name);
            }
            synchronized(this){genreCache=out;genreHost=expectedHost;}
            return new LinkedHashMap<>(out);
        }catch(JSONException ex){throw new IOException("Некорректный ответ каталога",ex);}
    }
    public Bitmap poster(Entry e){
        if(e==null||e.poster==null||e.poster.isEmpty()||(e.adult&&!adultEnabled)||!CatalogFilters.accepts(e.kind,e.year,hideOna,minYear))return null;
        try{
            Provider.Picture p=provider.picture(e.poster);if(p==null)return null;
            BitmapFactory.Options opts=new BitmapFactory.Options();
            opts.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(p.bytes,0,p.bytes.length,opts);
            if(opts.outWidth<=0||opts.outHeight<=0||opts.outWidth>8000||opts.outHeight>8000)return null;
            int sample=1;while(Math.max(opts.outWidth,opts.outHeight)/sample>960)sample*=2;
            opts.inSampleSize=sample;opts.inJustDecodeBounds=false;
            return BitmapFactory.decodeByteArray(p.bytes,0,p.bytes.length,opts);
        }catch(IOException|RuntimeException ex){return null;}
    }

    public static final class ExportOptions {
        public boolean csv,original,rating,comments,date,collections,includeAdult;
        public boolean[] lists={true,true,true,true};
        public boolean[] axes=new boolean[RatingMath.COUNT];
    }
    boolean exportEligible(Entry e,ExportOptions o){
        return AniBaseExport.eligible(e.list,e.hidden,e.adult,adultEnabled,o.includeAdult,o.lists);
    }
    public String export(ExportOptions o){
        List<AniBaseExport.Row> rows=new ArrayList<>();
        int[] order=priorities;
        for(Entry e:entries()){
            if(!exportEligible(e,o))continue;
            String title=o.original?first(e.original,e.title):first(e.title,e.original);
            double value=RatingMath.weighted(e.aspects,e.aspectScale,order);
            if(value<0)value=e.score;
            java.math.BigDecimal rating=value<0?null:java.math.BigDecimal.valueOf(value)
                .setScale(2,java.math.RoundingMode.HALF_UP);
            rows.add(new AniBaseExport.Row(title,labels[e.list],rating,ratingScale(e),e.aspects,
                e.liked,e.disliked,e.list==0?e.watched:null,e.collections));
        }
        return AniBaseExport.write(rows,o.csv,o.rating,o.axes,o.comments,o.date,o.collections);
    }

    private Uri.Builder request(String path){return new Uri.Builder().scheme("https").authority("catalog.local").path(path).appendQueryParameter("host",host);}
    private static void add(Uri.Builder b,String k,String v){if(v!=null&&!v.isEmpty())b.appendQueryParameter(k,v);}
    private JSONArray remoteList(Uri u)throws IOException{
        try{
            JSONObject response=new JSONObject(new String(provider.data(u),StandardCharsets.UTF_8));
            JSONObject body=response.optJSONObject("data");JSONArray rows=body==null?null:body.optJSONArray("animes");
            if(rows==null&&response.optJSONArray("errors")!=null)throw new Provider.InvalidQuery("Каталог не принял параметры");
            if(rows==null)throw new IOException("Каталог не вернул данные");
            return rows;
        }catch(JSONException e){throw new IOException("Некорректный ответ каталога",e);}
    }
    private synchronized Entry merge(Entry fresh){
        Entry saved=data.get(fresh.key);
        if(saved==null)return fresh;
        copyPersonal(saved,fresh);
        if(fresh.description.isEmpty())fresh.description=saved.description;
        if(fresh.episodes==0)fresh.episodes=saved.episodes;if(fresh.duration==0)fresh.duration=saved.duration;
        if(fresh.related.isEmpty())fresh.related=new ArrayList<>(saved.related);
        return fresh;
    }
    private static Entry person(JSONObject o){
        Entry e=new Entry();
        e.id=str(o,"id");e.key="shiki:"+e.id;e.title=first(str(o,"russian"),str(o,"name"),str(o,"japanese"),"Без названия");
        e.original=first(str(o,"japanese"),str(o,"name"),e.title);
        JSONObject art=o.optJSONObject("poster"),date=o.optJSONObject("airedOn");
        e.poster=art==null?"":str(art,"originalUrl");e.year=date==null?"":str(date,"year");
        e.kind=str(o,"kind");e.status=str(o,"status");e.ratingCode=str(o,"rating");e.adult="rx".equalsIgnoreCase(e.ratingCode);
        e.description=plain(str(o,"description"));e.episodes=o.optInt("episodes");e.duration=o.optInt("duration");
        JSONArray genres=o.optJSONArray("genres");
        if(genres!=null)for(int j=0;j<genres.length();j++){
            JSONObject g=genres.optJSONObject(j);if(g!=null){String n=first(str(g,"russian"),str(g,"name"));if(!n.isEmpty())e.genres.add(n);}
        }
        return e;
    }
    private static String plain(String s){
        return s.replaceAll("(?i)\\[(?:/)?(?:anime|manga|character|person|url|b|i|u|spoiler|quote|center|size|color)(?:=[^\\]\\r\\n]*)?\\]","")
            .replaceAll("(?is)<[^>]{1,250}>","").trim();
    }
    private static void copyPersonal(Entry a,Entry b){
        b.alias=a.alias;b.liked=a.liked;b.disliked=a.disliked;b.watched=a.watched;
        b.list=a.list;b.score=a.score;b.scale=a.scale;b.hidden=a.hidden;b.addedAt=a.addedAt;
        b.aspects=a.aspects.clone();b.aspectScale=a.aspectScale;
        b.personal=new ArrayList<>(a.personal);b.collections=new ArrayList<>(a.collections);
    }
    private static Entry copy(Entry e){return copy(e,true);}
    private static Entry copy(Entry e,boolean includeRelations){
        Entry n=new Entry();
        n.id=e.id;n.key=e.key;n.title=e.title;n.original=e.original;n.poster=e.poster;n.year=e.year;
        n.kind=e.kind;n.status=e.status;n.description=e.description;n.ratingCode=e.ratingCode;
        n.adult=e.adult;n.episodes=e.episodes;n.duration=e.duration;n.genres=new ArrayList<>(e.genres);
        copyPersonal(e,n);
        if(includeRelations)for(Entry relation:e.related)n.related.add(copy(relation,false));
        return n;
    }
    private static JSONObject entryJson(Entry e,boolean related){
        JSONObject o=new JSONObject();put(o,"key",e.key);put(o,"id",e.id);put(o,"title",e.title);put(o,"original",e.original);
        put(o,"poster",e.poster);put(o,"year",e.year);put(o,"kind",e.kind);put(o,"status",e.status);
        put(o,"description",e.description);put(o,"ratingCode",e.ratingCode);put(o,"adult",e.adult);
        put(o,"genres",new JSONArray(e.genres));put(o,"personal",new JSONArray(e.personal));put(o,"collections",new JSONArray(e.collections));
        put(o,"episodes",e.episodes);put(o,"duration",e.duration);put(o,"score",e.score);put(o,"scale",e.scale);
        put(o,"aspectScale",e.aspectScale);put(o,"aspects",jsonInts(e.aspects));
        put(o,"list",e.list);put(o,"addedAt",e.addedAt);put(o,"hidden",e.hidden);put(o,"liked",orNull(e.liked));put(o,"disliked",orNull(e.disliked));
        put(o,"watched",e.watched);put(o,"alias",e.alias);
        if(related){JSONArray a=new JSONArray();for(Entry t:e.related)a.put(entryJson(t,false));put(o,"related",a);}
        return o;
    }
    private static Entry readEntry(JSONObject o){
        Entry e=new Entry();
        e.key=str(o,"key");e.id=str(o,"id");e.title=str(o,"title");e.original=str(o,"original");
        e.poster=str(o,"poster");e.year=str(o,"year");e.kind=str(o,"kind");e.status=str(o,"status");e.description=str(o,"description");e.ratingCode=str(o,"ratingCode");
        e.adult=o.optBoolean("adult");e.episodes=o.optInt("episodes");e.duration=o.optInt("duration");e.score=o.optInt("score",-1);
        e.aspectScale=o.optInt("aspectScale",10)==5?5:10;
        int[] values=intArray(o.optJSONArray("aspects"));
        if(RatingMath.complete(values,e.aspectScale))e.aspects=values;
        e.scale=o.optInt("scale",10);e.list=o.optInt("list",-1);e.addedAt=o.optLong("addedAt");
        e.hidden=o.optBoolean("hidden");e.liked=o.isNull("liked")?null:str(o,"liked");e.disliked=o.isNull("disliked")?null:str(o,"disliked");
        e.watched=str(o,"watched");e.alias=str(o,"alias");
        e.genres=strings(o.optJSONArray("genres"));e.personal=strings(o.optJSONArray("personal"));e.collections=strings(o.optJSONArray("collections"));
        JSONArray related=o.optJSONArray("related");if(related!=null)for(int j=0;j<related.length();j++){JSONObject v=related.optJSONObject(j);if(v!=null)e.related.add(readEntry(v));}
        return e;
    }
    private static JSONArray jsonInts(int[] values){
        JSONArray out=new JSONArray();for(int n:values)out.put(n);return out;
    }
    private static int[] intArray(JSONArray value){
        if(value==null||value.length()!=RatingMath.COUNT)return new int[0];
        int[] out=new int[RatingMath.COUNT];
        for(int i=0;i<out.length;i++)out[i]=value.optInt(i,-1);
        return out;
    }
    private static List<String> strings(JSONArray a){List<String> r=new ArrayList<>();if(a!=null)for(int i=0;i<a.length();i++){String s=a.optString(i,"");if(!s.isEmpty())r.add(s);}return r;}
    private static String first(String... s){for(String v:s)if(!empty(v))return v;return "";}
    private static boolean empty(String s){return s==null||s.trim().isEmpty();}
    private static String str(JSONObject o,String k){return o.isNull(k)?"":o.optString(k,"");}
    private static Object orNull(Object v){return v==null?JSONObject.NULL:v;}
    private static void put(JSONObject o,String k,Object v){try{o.put(k,v);}catch(JSONException bad){throw new IllegalArgumentException(bad);}}
    private static String cleanName(String name){if(name==null)return "";String n=name.trim();return n.length()>80?n.substring(0,80):n;}
}
