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
    public volatile String host=DEFAULT_HOST,theme="dark",size="normal",adultMode="all";
    public volatile int scale=10;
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
    private volatile String unsupportedOnaExclusionHost;

    public NativeLibrary(Context context){
        preferences=context.getSharedPreferences("native-library-1",Context.MODE_PRIVATE);
        provider=new Provider(context.getCacheDir());
        try {
            JSONObject s=new JSONObject(preferences.getString("settings","{}"));
            host=Provider.providerHost(str(s,"host"));
            String t=str(s,"theme"), z=str(s,"size");
            theme="light".equals(t)?"light":"dark";
            size=("small".equals(z)||"large".equals(z))?z:"normal";
            scale=s.optInt("scale",10)==5?5:10;
            review=s.optBoolean("review",true);
            adultEnabled=s.optBoolean("adultEnabled");
            coverRight=s.optBoolean("coverRight");
            hideOna=s.optBoolean("hideOna",true);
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
        public int episodes,duration,score=-1,scale=10,list=-1;
        public boolean hidden,adult;
        public long addedAt;
        public List<String> genres=new ArrayList<>(),personal=new ArrayList<>(),collections=new ArrayList<>();
        public List<Entry> related=new ArrayList<>();
        public String name(){return alias==null||alias.trim().isEmpty()?title:alias;}
    }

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
    /** Presentation filter only; saved ONA remain available to exports and can be shown again. */
    public synchronized boolean isVisible(Entry e){
        if(e==null||e.hidden||(!adultEnabled&&e.adult)||(hideOna&&isOna(e.kind)))return false;
        Entry saved=data.get(e.key);
        return saved==null||!saved.hidden;
    }
    public boolean visible(Entry e){return isVisible(e);}
    private static boolean isOna(String kind){return "ona".equalsIgnoreCase(kind);}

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
        put(s,"collections",new JSONArray(collectionNames));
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

    public List<Entry> search(String status,String query,String year,String kind,String genre,int page)throws IOException{
        if(page>250){setPageRawCount(0);return new ArrayList<>();}
        final String requestHost=host;
        final boolean exclusion=hideOna;
        final String requestedKind=exclusion&&isOna(kind)?null:kind;
        String mode=adultEnabled?adultMode:"normal";
        boolean pushExclusion=exclusion&&empty(requestedKind)&&!requestHost.equals(unsupportedOnaExclusionHost);
        JSONArray a;
        try{
            a=remoteList(catalogUri(requestHost,status,query,year,requestedKind,genre,page,mode,pushExclusion));
        }catch(Provider.InvalidQuery invalid){
            if(!pushExclusion)throw invalid;
            // Do not retry transport/rate-limit failures. Older servers may reject the negative filter.
            a=remoteList(catalogUri(requestHost,status,query,year,requestedKind,genre,page,mode,false));
            unsupportedOnaExclusionHost=requestHost;
        }
        List<Entry> out=new ArrayList<>();
        for(int i=0;i<a.length();i++){
            JSONObject o=a.optJSONObject(i);
            if(o==null)continue;
            Entry e=merge(person(o));
            if(!e.id.isEmpty()&&isVisible(e)&&(!"normal".equals(mode)||!e.adult)&&(!"rx".equals(mode)||e.adult))out.add(e);
        }
        setPageRawCount(a.length());
        return out;
    }
    private static Uri catalogUri(String host,String status,String query,String year,String kind,String genre,int page,String mode,boolean excludeOna){
        Uri.Builder u=new Uri.Builder().scheme("https").authority("catalog.local").path("/catalog").appendQueryParameter("host",host);
        add(u,"status",status);add(u,"q",query);add(u,"year",year);add(u,"kind",kind);add(u,"genre",genre);
        u.appendQueryParameter("page",Integer.toString(Math.max(1,page)));
        if("rx".equals(mode))u.appendQueryParameter("adult","rx");
        if(excludeOna)u.appendQueryParameter("exclude_ona","1");
        return u.build();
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
        if(e==null||e.poster==null||e.poster.isEmpty()||(e.adult&&!adultEnabled)||(hideOna&&isOna(e.kind)))return null;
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
    }
    public String export(ExportOptions o){
        StringBuilder out=new StringBuilder(); List<String> columns=new ArrayList<>();
        columns.add("title");columns.add("list");
        if(o.rating){columns.add("rating");columns.add("rating_max");}
        if(o.comments){columns.add("liked");columns.add("disliked");}
        if(o.date)columns.add("watched_on");if(o.collections)columns.add("collections");
        int count=0;if(o.csv)out.append(String.join(",",columns)).append("\r\n");
        for(Entry e:entries()){
            if(e.hidden||e.list<0||e.list>=4||!o.lists[e.list]||(e.adult&&(!adultEnabled||!o.includeAdult)))continue;
            count++;
            String title=o.original?first(e.original,e.title):e.title;
            String date=o.date&&e.list==0&&!empty(e.watched)?e.watched:null;
            if(o.csv){
                List<String> cells=new ArrayList<>();cells.add(title);cells.add(labels[e.list]);
                if(o.rating){cells.add(e.score<1?null:Integer.toString(e.score));cells.add(e.score<1?null:Integer.toString(e.scale));}
                if(o.comments){cells.add(comment(e.liked));cells.add(comment(e.disliked));}
                if(o.date)cells.add(date);if(o.collections)cells.add(new JSONArray(e.collections).toString());
                for(int j=0;j<cells.size();j++){if(j>0)out.append(',');out.append(csv(cells.get(j)));}
                out.append("\r\n");
            }else{
                JSONObject row=new JSONObject();put(row,"title",title);put(row,"list",labels[e.list]);
                if(o.rating){
                    if(e.score<1)put(row,"rating",JSONObject.NULL);
                    else{JSONObject score=new JSONObject();put(score,"value",e.score);put(score,"max",e.scale);put(row,"rating",score);}
                }
                if(o.comments){put(row,"liked",orNull(comment(e.liked)));put(row,"disliked",orNull(comment(e.disliked)));}
                if(o.date)put(row,"watched_on",orNull(date));
                if(o.collections)put(row,"collections",new JSONArray(e.collections));
                out.append(row).append('\n');
            }
        }
        return count==0?"":out.toString();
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
        e.scale=o.optInt("scale",10);e.list=o.optInt("list",-1);e.addedAt=o.optLong("addedAt");
        e.hidden=o.optBoolean("hidden");e.liked=o.isNull("liked")?null:str(o,"liked");e.disliked=o.isNull("disliked")?null:str(o,"disliked");
        e.watched=str(o,"watched");e.alias=str(o,"alias");
        e.genres=strings(o.optJSONArray("genres"));e.personal=strings(o.optJSONArray("personal"));e.collections=strings(o.optJSONArray("collections"));
        JSONArray related=o.optJSONArray("related");if(related!=null)for(int j=0;j<related.length();j++){JSONObject v=related.optJSONObject(j);if(v!=null)e.related.add(readEntry(v));}
        return e;
    }
    private static List<String> strings(JSONArray a){List<String> r=new ArrayList<>();if(a!=null)for(int i=0;i<a.length();i++){String s=a.optString(i,"");if(!s.isEmpty())r.add(s);}return r;}
    private static String first(String... s){for(String v:s)if(!empty(v))return v;return "";}
    private static boolean empty(String s){return s==null||s.trim().isEmpty();}
    private static String str(JSONObject o,String k){return o.isNull(k)?"":o.optString(k,"");}
    private static Object orNull(Object v){return v==null?JSONObject.NULL:v;}
    private static void put(JSONObject o,String k,Object v){try{o.put(k,v);}catch(JSONException bad){throw new IllegalArgumentException(bad);}}
    private static String cleanName(String name){if(name==null)return "";String n=name.trim();return n.length()>80?n.substring(0,80):n;}
    private static String comment(String c){return c==null?null:empty(c)?"Воздержался от ответа":c;}
    private static String csv(String s){
        if(s==null)return "";
        String t=s.trim();if((!t.isEmpty()&&"=+@-".indexOf(t.charAt(0))>=0)||s.startsWith("\t")||s.startsWith("\r")||s.startsWith("\n"))s="'"+s;
        return "\""+s.replace("\"","\"\"")+"\"";
    }
}
