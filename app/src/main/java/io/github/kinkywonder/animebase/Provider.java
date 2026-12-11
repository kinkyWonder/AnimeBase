package io.github.kinkywonder.animebase;

import android.net.Uri;
import android.graphics.BitmapFactory;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.List;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class Provider {
    private static final String DEFAULT = "shikimori.io";
    private static final String UA = "AniBase/0.3 (https://github.com/kinkyWonder/AnimeBase)";
    static final int LIMIT = 30;
    private static final int MAX_JSON = 3_000_000;
    private static final int MAX_POSTER = 4_000_000;
    private static final long IMAGE_BUDGET = 60_000_000;
    private static final String FIELDS = "id malId name russian japanese kind status rating airedOn{year month day} episodesAired "
        + "poster{originalUrl mainUrl} genres{id name russian}";
    private final File cache,legacyCache;
    Provider(File stableDir,File cacheDir) {
        cache=new File(stableDir,"posters-v2");
        legacyCache=new File(cacheDir,"posters");
    }

    byte[] data(Uri request) throws IOException {
        final String path=request.getPath();
        final String host=providerHost(request.getQueryParameter("host"));
        if ("/genres".equals(path)) {
            return get(new URL("https://"+host+"/api/genres"),MAX_JSON,false).bytes;
        }
        final String arguments;
        final String extra;
        if ("/details".equals(path)) {
            String id=number(request.getQueryParameter("id"),1,999999999);
            if (id==null) throw new IOException("Invalid ID");
            arguments="ids:"+JSONObject.quote(id)+",limit:1,censored:false";
            extra=" description episodes duration related{relationRu anime{"+FIELDS+"}}";
        } else {
            StringBuilder args=new StringBuilder("limit:"+LIMIT+",censored:false");
            String page=number(request.getQueryParameter("page"),1,250);
            bit(args,"page",page==null?"1":page,false);
            String status=request.getQueryParameter("status");
            if (oneOf(status,"ongoing","anons","released")) bit(args,"status",status,true);
            String kind=request.getQueryParameter("kind");
            if (oneOf(kind,"tv","ova","movie","ona","special","tv_special","music","cm","pv")) bit(args,"kind",kind,true);
            else if ("1".equals(request.getQueryParameter("exclude_ona"))) bit(args,"kind","!ona",true);
            String year=number(request.getQueryParameter("year"),1907,2199);
            String minYear=number(request.getQueryParameter("min_year"),1907,2199);
            bit(args,"season",year!=null?year:minYear!=null?minYear+"_2199":null,true);
            bit(args,"genre",number(request.getQueryParameter("genre"),1,9999),true);
            if ("rx".equals(request.getQueryParameter("adult"))) bit(args,"rating","rx",true);
            else bit(args,"rating","!rx",true);
            String search=request.getQueryParameter("q");
            if (search!=null && !search.trim().isEmpty()) {
                search=search.trim();
                if (search.length()>120) search=search.substring(0,120);
                bit(args,"search",search,true);
            }
            arguments=args.toString();
            extra="";
        }
        String query="{animes("+arguments+"){"+FIELDS+extra+"}}";
        return graphql(host,query);
    }

    byte[] catalog(String host,CatalogQuery query,int page,boolean pushFilters,boolean hideOna,
            int floor,int fallbackFloor)throws IOException {
        StringBuilder args=new StringBuilder("limit:"+LIMIT+",censored:false");
        bit(args,"rating",query.adultOnly?"rx":"!rx",true);
        String status=query.requestedStatus();
        if(!status.isEmpty())bit(args,"status",status,true);
        if(!query.text.isEmpty()){
            String value=query.text.substring(0,Math.min(query.text.length(),120));
            if(Character.isHighSurrogate(value.charAt(value.length()-1)))value=value.substring(0,value.length()-1);
            bit(args,"search",value,true);
        }
        bit(args,"page",Integer.toString(page),false);
        if(fallbackFloor>0){
            bit(args,"status","ongoing,released",true);
            bit(args,"order","popularity",false);
        }
        if(pushFilters){
            Set<String> excludedKinds=new LinkedHashSet<>(query.excludeKinds);
            if(query.curated()&&hideOna)excludedKinds.add("ona");
            bit(args,"kind",joinedFilters(query.includeKinds,excludedKinds),true);
            bit(args,"genre",joinedFilters(query.includeGenres,query.excludeGenres),true);
            int start=Math.max(query.fromYear,Math.max(floor,fallbackFloor));
            int end=query.toYear;
            if(start>0||end>0){
                start=start==0?1907:start;end=end==0?2199:end;
                if(start<=end)bit(args,"season",start==end?Integer.toString(start):start+"_"+end,true);
            }
        } else if(fallbackFloor>0){
            // Preserve a bounded, recent candidate pool even if combined filters are unavailable.
            bit(args,"season",fallbackFloor+"_2199",true);
        }
        return graphql(providerHost(host),"{animes("+args+"){"+FIELDS+"}}");
    }

    private static String joinedFilters(Set<String> includes,Set<String> excludes){
        List<String> result=new ArrayList<>();
        for(String value:includes)if(!excludes.contains(value))result.add(value);
        for(String value:excludes)result.add("!"+value);
        return result.isEmpty()?null:join(result);
    }

    private static String join(List<String> values){
        StringBuilder out=new StringBuilder();
        for(String value:values){if(out.length()>0)out.append(',');out.append(value);}
        return out.toString();
    }

    byte[] rxGenreRows(String host)throws IOException {
        // Use tags observed on RX-rated records; Shikimori's general genre list has no rating scope.
        StringBuilder query=new StringBuilder("{");
        for(int page=1;page<=4;page++)
            query.append("p").append(page).append(":animes(page:").append(page)
                .append(",limit:30,order:popularity,rating:\"rx\",censored:false){rating genres{id name russian}} ");
        return graphql(providerHost(host),query.append('}').toString());
    }

    byte[] bookmarkSearch(String host,List<String> names,boolean allowAdult)throws IOException {
        if(names.isEmpty()||names.size()>6)throw new IOException("Некорректный набор запросов");
        StringBuilder query=new StringBuilder("{");
        for(int i=0;i<names.size();i++){
            String value=names.get(i);
            if(value.length()>120)value=value.substring(0,120);
            if(!value.isEmpty()&&Character.isHighSurrogate(value.charAt(value.length()-1)))
                value=value.substring(0,value.length()-1);
            query.append("q").append(i).append(":animes(limit:8,censored:false");
            if(!allowAdult)bit(query,"rating","!rx",true);
            bit(query,"search",value,true);
            query.append("){").append(FIELDS).append(" english synonyms} ");
        }
        return graphql(providerHost(host),query.append('}').toString());
    }

    private byte[] graphql(String host,String query)throws IOException {
        byte[] body=("{\"query\":"+JSONObject.quote(query)+"}").getBytes(StandardCharsets.UTF_8);
        return request(new URL("https://"+host+"/api/graphql"),MAX_JSON,false,body).bytes;
    }

    private static void bit(StringBuilder args,String key,String value,boolean quote) {
        if (value!=null) args.append(',').append(key).append(':').append(quote?JSONObject.quote(value):value);
    }
    private static boolean oneOf(String x,String... allowed) {
        if (x==null) return false;
        for (String item:allowed) if (x.equals(item)) return true;
        return false;
    }
    private static String number(String str,int min,int max) {
        if (str==null||!str.matches("[0-9]{1,9}")) return null;
        int n=Integer.parseInt(str);
        return n>=min&&n<=max?Integer.toString(n):null;
    }
    static String providerHost(String host) {
        return oneOf(host,DEFAULT,"shikimori.one")?host:DEFAULT;
    }

    static final class InvalidQuery extends IOException { InvalidQuery(String message){super(message);} }

    static final class Picture {
        final String mime;
        final byte[] bytes;
        Picture(String mime,byte[] bytes){this.mime=mime;this.bytes=bytes;}
    }

    /** Never key a canonical poster by a transient asset URL. Legacy downloads remain reusable. */
    Picture picture(String identity,String source,String alternate,String shikiId,String malId,String host,boolean coverFallback) {
        final File canonical=new File(cache,key("anibase-cover-v2:"+identity));
        Picture saved=readPicture(canonical);
        if(saved!=null)return saved;
        Picture picture=directPicture(source);
        if(picture==null&&!java.util.Objects.equals(source,alternate))picture=directPicture(alternate);
        if(picture==null&&number(shikiId,1,999999999)!=null&&(malId==null||malId.isEmpty())){
            // Previously saved v0.2 records did not persist malId or resized URLs.
            // Rehydrate public metadata only after the stable cache / saved URLs fail.
            try{
                JSONObject response=new JSONObject(new String(graphql(providerHost(host),
                    "{animes(ids:"+JSONObject.quote(shikiId)+",limit:1,censored:false){id malId poster{originalUrl mainUrl}}}"),StandardCharsets.UTF_8));
                JSONObject data=response.optJSONObject("data");
                org.json.JSONArray rows=data==null?null:data.optJSONArray("animes");
                JSONObject row=rows==null?null:rows.optJSONObject(0);
                if(row!=null&&shikiId.equals(row.optString("id"))){
                    malId=row.optString("malId","");
                    JSONObject poster=row.optJSONObject("poster");
                    if(poster!=null){
                        String full=poster.optString("originalUrl",""), small=poster.optString("mainUrl","");
                        if(!java.util.Objects.equals(source,full)&&!java.util.Objects.equals(alternate,full))picture=directPicture(full);
                        if(picture==null&&!java.util.Objects.equals(source,small)&&!java.util.Objects.equals(alternate,small)
                            &&!java.util.Objects.equals(full,small))picture=directPicture(small);
                    }
                }
            }catch(IOException|org.json.JSONException|RuntimeException ignored){ /* Retain the placeholder if the provider is unavailable. */ }
        }
        if(coverFallback&&picture==null&&number(malId,1,999999999)!=null)picture=malPicture(malId);
        if(picture!=null)savePicture(canonical,picture);
        return picture;
    }

    private static final Pattern META_TAG=Pattern.compile("(?i)<meta\\b[^>]{1,2500}>");
    private static final Pattern META_ATTR=Pattern.compile("(?i)\\b(property|content)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')");
    private long nextMalRequest;

    private Picture malPicture(String malId) {
        try{
            URL page=new URL("https://myanimelist.net/anime/"+malId);
            long delay;
            synchronized(this){
                long now=android.os.SystemClock.elapsedRealtime();
                delay=Math.max(0,nextMalRequest-now);
                nextMalRequest=now+delay+350;
            }
            if(delay>0)Thread.sleep(delay);
            for(int hop=0;hop<3;hop++){
                if(!malPage(page,malId))return null;
                HttpURLConnection c=(HttpURLConnection)page.openConnection();
                try{
                    c.setInstanceFollowRedirects(false);
                    c.setConnectTimeout(4000);c.setReadTimeout(5500);
                    c.setRequestProperty("User-Agent",UA);
                    c.setRequestProperty("Accept","text/html");
                    int status=c.getResponseCode();
                    if(status>=300&&status<400){
                        String to=c.getHeaderField("Location");if(to==null)return null;
                        page=new URL(page,to);continue;
                    }
                    if(status!=200)return null;
                    try(InputStream in=c.getInputStream()){
                        String art=malArtwork(readHead(in),malId);
                        return art==null?null:directPicture(art);
                    }
                }finally{c.disconnect();}
            }
        }catch(InterruptedException ex){Thread.currentThread().interrupt();}
        catch(IOException|RuntimeException ignored){ /* An unavailable fallback never hides a saved cover. */ }
        return null;
    }

    private static String readHead(InputStream in)throws IOException {
        final int limit=192_000;
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] buffer=new byte[4096];
        for(int i=0;i<limit;){
            int count=in.read(buffer,0,Math.min(buffer.length,limit-i));
            if(count==-1)break;
            out.write(buffer,0,count);i+=count;
            // Do not download the rest of the public profile beyond the metadata.
            if(i%16384<buffer.length){
                String text=new String(out.toByteArray(),StandardCharsets.UTF_8);
                int end=text.toLowerCase(Locale.ROOT).indexOf("</head>");
                if(end>=0)return text.substring(0,end);
            }
        }
        String text=new String(out.toByteArray(),StandardCharsets.UTF_8);
        int end=text.toLowerCase(Locale.ROOT).indexOf("</head>");
        return end>=0?text.substring(0,end):text;
    }

    static String malArtwork(String html,String malId) {
        if(number(malId,1,999999999)==null)return null;
        String canonical=null,asset=null;
        Matcher tags=META_TAG.matcher(html);
        while(tags.find()&&(canonical==null||asset==null)){
            Matcher attrs=META_ATTR.matcher(tags.group());
            String property=null,content=null;
            while(attrs.find()){
                String val=attrs.group(2)==null?attrs.group(3):attrs.group(2);
                if("property".equalsIgnoreCase(attrs.group(1)))property=val;
                else if("content".equalsIgnoreCase(attrs.group(1)))content=val;
            }
            if(content==null)continue;
            if("og:url".equals(property))canonical=content;
            else if("og:image".equals(property))asset=content;
        }
        if(canonical==null||asset==null)return null;
        canonical=canonical.replace("&amp;","&");
        asset=asset.replace("&amp;","&");
        try{
            return malPage(new URL(canonical),malId)&&malCover(new URL(asset))?asset:null;
        }catch(IOException ignored){return null;}
    }
    private static boolean malPage(URL url,String malId){
        return trustedHttps(url)&&"myanimelist.net".equalsIgnoreCase(url.getHost())&&url.getQuery()==null
            &&url.getPath().matches("/anime/"+malId+"(?:/[^/]+)?/?");
    }
    private static boolean malCover(URL url){
        return trustedHttps(url)&&"cdn.myanimelist.net".equalsIgnoreCase(url.getHost())
            &&url.getPath().matches("/images/anime/[0-9]{1,8}/[A-Za-z0-9_-]{1,120}\\.(?:jpg|jpeg|png|webp)");
    }
    private static boolean trustedHttps(URL url){
        return "https".equals(url.getProtocol())&&url.getPort()==-1&&url.getUserInfo()==null&&url.getRef()==null;
    }

    private Picture directPicture(String source) {
        if(source==null||source.isEmpty()||source.length()>1000)return null;
        try{
            URL url=new URL(source);
            if(!allowed(url,true))return null;
            Picture picture=readPicture(new File(legacyCache,key(source)));
            if(picture!=null)return picture;
            Picture downloaded=get(url,MAX_POSTER,true);
            String mime=validImage(downloaded.bytes);
            return mime==null?null:new Picture(mime,downloaded.bytes);
        }catch(IOException|RuntimeException ignored){return null;}
    }

    private static Picture readPicture(File file) {
        if(!file.isFile())return null;
        try(InputStream in=new FileInputStream(file)){
            byte[] bytes=read(in,MAX_POSTER);
            String mime=validImage(bytes);
            if(mime!=null){file.setLastModified(System.currentTimeMillis());return new Picture(mime,bytes);}
        }catch(IOException|RuntimeException ignored){ /* A subsequent online read can repair the entry. */ }
        file.delete();
        return null;
    }

    private void savePicture(File file,Picture picture) {
        if(!cache.isDirectory()&&!cache.mkdirs())return;
        try{
            File tmp=File.createTempFile("cover-", ".temp",cache);
            try{
                try(OutputStream out=new FileOutputStream(tmp)){out.write(picture.bytes);}
                if(tmp.renameTo(file))pruneCache();
            }finally{tmp.delete();}
        }catch(IOException|RuntimeException ignored){ /* Cache failures do not discard a valid image. */ }
    }

    private static String validImage(byte[] bytes) {
        String mime=imageMime(bytes);
        if(mime==null)return null;
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
        return opts.outWidth>=32&&opts.outHeight>=32&&opts.outWidth<=8000&&opts.outHeight<=8000?mime:null;
    }

    private synchronized void pruneCache() {
        File[] files=cache.listFiles((dir,name)->name.matches("[0-9a-f]{64}"));
        if (files==null) return;
        long total=0;
        for(File f:files) total+=f.length();
        if(total<=IMAGE_BUDGET) return;
        Arrays.sort(files,Comparator.comparingLong(File::lastModified));
        for(File f:files) {
            long length=f.length();
            if(f.delete()) total-=length;
            if(total<=IMAGE_BUDGET) break;
        }
    }

    private Picture get(URL url,int limit,boolean img)throws IOException {
        return request(url,limit,img,null);
    }

    private Picture request(URL url,int limit,boolean image,byte[] send)throws IOException {
        for(int hop=0;hop<3;hop++){
            if(!allowed(url,image)) throw new IOException("Invalid provider URL");
            HttpURLConnection c=(HttpURLConnection)url.openConnection();
            try {
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(image?4000:7000);
                c.setReadTimeout(image?5500:10000);
                c.setRequestProperty("User-Agent",UA);
                c.setRequestProperty("Accept",image?"image/jpeg, image/png, image/webp":"application/json");
                if(image&&malCover(url))c.setRequestProperty("Referer","https://myanimelist.net/");
                if(send!=null){
                    c.setRequestMethod("POST");
                    c.setDoOutput(true);
                    c.setFixedLengthStreamingMode(send.length);
                    c.setRequestProperty("Content-Type","application/json; charset=utf-8");
                    try(OutputStream out=c.getOutputStream()){out.write(send);}
                }
                int status=c.getResponseCode();
                if(status>=300&&status<400){
                    String location=c.getHeaderField("Location");
                    if(location==null)throw new IOException("Incomplete redirect");
                    url=new URL(url,location);
                    continue;
                }
                if(send!=null&&(status==400||status==422))throw new InvalidQuery("Provider status "+status);
                if(status!=200)throw new IOException("Provider status "+status);
                if(c.getContentLength()>limit)throw new IOException("Too much data");
                try(InputStream in=c.getInputStream()){
                    return new Picture(c.getContentType(),read(in,limit));
                }
            } finally {c.disconnect();}
        }
        throw new IOException("Too many redirects");
    }

    static boolean allowed(URL url,boolean image){
        if(!trustedHttps(url))return false;
        if(image&&malCover(url))return true;
        final String host=url.getHost().toLowerCase(Locale.ROOT);
        final String path=url.getPath();
        if(!image)return oneOf(host,DEFAULT,"shikimori.one")&&oneOf(path,"/api/graphql","/api/genres");
        return oneOf(host,DEFAULT,"shikimori.one","desu.shikimori.one","desu.shikimori.io",
            "cdn.shikimori.one","cdn.shikimori.io")&&
            path.matches("/(?:uploads/poster/animes|system/animes)/[A-Za-z0-9/_-]+\\.(?:jpg|jpeg|webp|png)");
    }

    private static byte[] read(InputStream in,int max)throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] b=new byte[8192];
        int n;
        while((n=in.read(b))!=-1) {
            if(out.size()>max-n)throw new IOException("Response too large");
            out.write(b,0,n);
        }
        return out.toByteArray();
    }
    static String imageMime(byte[] b) {
        if(b.length<12)return null;
        if((b[0]&255)==255&&(b[1]&255)==216&&(b[2]&255)==255)return "image/jpeg";
        if((b[0]&255)==137&&b[1]=='P'&&b[2]=='N'&&b[3]=='G')return "image/png";
        if(b[0]=='R'&&b[1]=='I'&&b[2]=='F'&&b[3]=='F'&&b[8]=='W'&&b[9]=='E'&&b[10]=='B'&&b[11]=='P')return "image/webp";
        return null;
    }
    private static String key(String src) {
        try {
            byte[] hash=MessageDigest.getInstance("SHA-256").digest(src.getBytes(StandardCharsets.UTF_8));
            StringBuilder s=new StringBuilder();
            for(byte b:hash)s.append(Character.forDigit((b>>>4)&15,16)).append(Character.forDigit(b&15,16));
            return s.toString();
        } catch(NoSuchAlgorithmException ex){throw new AssertionError(ex);}
    }
}
