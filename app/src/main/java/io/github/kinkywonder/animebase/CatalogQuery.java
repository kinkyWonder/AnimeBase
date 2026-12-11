package io.github.kinkywonder.animebase;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

public final class CatalogQuery {
    public enum Feed { TRENDING, ONGOING, ANNOUNCEMENTS, SEARCH }

    static final Set<String> KINDS=Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(
        "tv","movie","ova","ona","special","tv_special","music","cm","pv")));
    public final Feed feed;
    public final String text,status;
    public final int fromYear,toYear;
    public final Set<String> includeKinds,excludeKinds,includeGenres,excludeGenres;
    public final boolean adultOnly;

    public CatalogQuery(Feed feed,String text,int fromYear,int toYear,Set<String> includeKinds,
        Set<String> excludeKinds,Set<String> includeGenres,Set<String> excludeGenres,boolean adultOnly){
        this(feed,text,fromYear,toYear,includeKinds,excludeKinds,includeGenres,excludeGenres,adultOnly,"");
    }
    public CatalogQuery(Feed feed,String text,int fromYear,int toYear,Set<String> includeKinds,
        Set<String> excludeKinds,Set<String> includeGenres,Set<String> excludeGenres,boolean adultOnly,String status){
        this.feed=feed==null?Feed.SEARCH:feed;
        this.text=text==null?"":text.trim();
        this.status="ongoing".equals(status)||"released".equals(status)||"anons".equals(status)?status:"";
        this.fromYear=bound(fromYear); this.toYear=bound(toYear);
        this.includeKinds=values(includeKinds,true);this.excludeKinds=values(excludeKinds,true);
        this.includeGenres=values(includeGenres,false);this.excludeGenres=values(excludeGenres,false);
        this.adultOnly=adultOnly;
    }
    public boolean curated(){return feed!=Feed.SEARCH||text.isEmpty();}
    public String requestedStatus(){
        return feed==Feed.ONGOING?"ongoing":feed==Feed.ANNOUNCEMENTS?"anons":feed==Feed.SEARCH?status:"";
    }
    private static int bound(int year){return year>=1907&&year<=2199?year:0;}
    private static Set<String> values(Set<String> values,boolean kinds){
        Set<String> out=new LinkedHashSet<>();if(values!=null)for(String raw:values){
            if(raw==null)continue;String value=raw.trim();
            if(kinds?KINDS.contains(value):value.matches("[0-9]{1,4}"))out.add(value);
        }
        return Collections.unmodifiableSet(out);
    }
}
