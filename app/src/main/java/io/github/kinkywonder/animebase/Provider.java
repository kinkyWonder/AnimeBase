package io.github.kinkywonder.animebase;

import android.net.Uri;
import org.json.JSONObject;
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

final class Provider {
    private static final String DEFAULT = "shikimori.io";
    private static final String UA = "AniBase/0.2 (https://github.com/kinkyWonder/AnimeBase)";
    static final int LIMIT = 30;
    private static final int MAX_JSON = 3_000_000;
    private static final int MAX_POSTER = 4_000_000;
    private static final long IMAGE_BUDGET = 60_000_000;
    private static final String FIELDS = "id name russian japanese kind status rating airedOn{year} "
        + "poster{originalUrl} genres{id name russian}";
    private final File cache;
    Provider(File cacheDir) { cache=new File(cacheDir,"posters"); }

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

    Picture picture(String source) throws IOException {
        if (source==null||source.length()>390) return null;
        URL url=new URL(source);
        if (!allowed(url,true)) return null;
        final File file=new File(cache,key(source));
        if (file.isFile()) {
            try (InputStream in=new FileInputStream(file)) {
                byte[] bytes=read(in,MAX_POSTER);
                String mime=imageMime(bytes);
                if (mime!=null) { file.setLastModified(System.currentTimeMillis()); return new Picture(mime,bytes); }
            } catch (IOException ignored) { /* Network can replace an invalid cache entry. */ }
            file.delete();
        }
        Picture downloaded=get(url,MAX_POSTER,true);
        String mime=imageMime(downloaded.bytes);
        if (mime==null) return null;
        if (cache.isDirectory()||cache.mkdirs()) {
            File tmp=File.createTempFile("cover-", ".temp",cache);
            try {
                try(OutputStream out=new FileOutputStream(tmp)){out.write(downloaded.bytes);}
                if(tmp.renameTo(file)) pruneCache();
            } finally { tmp.delete(); }
        }
        return new Picture(mime,downloaded.bytes);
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
                c.setConnectTimeout(7000);
                c.setReadTimeout(10000);
                c.setRequestProperty("User-Agent",UA);
                c.setRequestProperty("Accept",image?"image/jpeg, image/png, image/webp":"application/json");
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
        if(!"https".equals(url.getProtocol())||url.getPort()!=-1||url.getUserInfo()!=null||
            url.getRef()!=null)return false;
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
