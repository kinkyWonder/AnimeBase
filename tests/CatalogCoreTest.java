package io.github.kinkywonder.animebase;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public final class CatalogCoreTest {
    private static Set<String> set(String... values){return new HashSet<>(Arrays.asList(values));}

    private static CatalogQuery query(CatalogQuery.Feed feed,String text,boolean rx){
        return new CatalogQuery(feed,text,0,0,null,null,null,null,rx);
    }

    private static boolean show(CatalogQuery q,String kind,String year,String status,int aired,
            Set<String> genres,boolean hidden,boolean rx,int list,boolean adultEnabled){
        return CatalogPolicy.visible(q,kind,year,status,aired,genres,hidden,rx,list,adultEnabled,true,2020,1);
    }

    private static void check(boolean value,String what){
        if(!value)throw new AssertionError(what);
    }

    public static void main(String[] args){
        CatalogQuery typed=query(CatalogQuery.Feed.SEARCH,"Искомый тайтл",false);
        CatalogQuery blank=query(CatalogQuery.Feed.SEARCH,"  ",false);
        CatalogQuery trending=query(CatalogQuery.Feed.TRENDING,"",false);
        CatalogQuery airing=query(CatalogQuery.Feed.ONGOING,"",false);
        CatalogQuery announced=query(CatalogQuery.Feed.ANNOUNCEMENTS,"",false);
        CatalogQuery adult=query(CatalogQuery.Feed.SEARCH,"name",true);
        Set<String> drama=set("8","22");
        check(show(typed,"ona","2010","released",0,drama,false,false,0,false),"typed search ignores global ONA, year and list");
        check(!show(blank,"ona","2010","released",0,drama,false,false,0,false),"blank search does not bypass global filters");
        check(!show(typed,"ona","2010","released",0,drama,true,false,0,false),"even typed search respects manually hidden");
        check(!show(trending,"ona","2025","released",0,drama,false,false,-1,false),"curated applies ONA");
        check(!show(trending,"tv","2019","released",0,drama,false,false,-1,false),"curated applies year floor");
        check(!show(trending,"tv","2025","released",0,drama,false,false,0,false),"curated applies configured list exclusions");
        check(show(trending,"tv","2025","released",0,drama,false,false,1,false),"other lists remain visible in curated");
        check(show(airing,"tv","2025","ongoing",2,drama,false,false,-1,false),"live ongoing");
        check(!show(airing,"tv","2025","released",2,drama,false,false,-1,false),"released is not ongoing");
        check(show(announced,"tv","2025","anons",0,drama,false,false,-1,false),"announcement with no released episodes");
        check(!show(announced,"tv","2025","anons",1,drama,false,false,-1,false),"announcement never shows an already aired episode");
        check(show(adult,"movie","2010","released",0,drama,false,true,0,true),"explicit search includes RX only when enabled");
        check(!show(adult,"movie","2010","released",0,drama,false,true,0,false),"global adult gate");
        check(!show(adult,"movie","2010","released",0,drama,false,false,0,true),"adult search excludes non-RX");
        check(!show(typed,"movie","2010","released",0,drama,false,true,0,true),"normal search is non-RX");
        check(CatalogPolicy.libraryVisible(false,false),"personal library visibility is independent of curation");
        check(!CatalogPolicy.libraryVisible(true,false)&&CatalogPolicy.libraryVisible(true,true),"personal library age gate");
        CatalogQuery explicit=new CatalogQuery(CatalogQuery.Feed.SEARCH,"x",2008,2015,
            set("tv","movie"),set("movie"),set("8","22"),set("12"),false,"released");
        check(show(explicit,"tv","2010","released",0,drama,false,false,0,false),"explicit filters match despite global defaults");
        check(!show(explicit,"tv","2016","released",0,drama,false,false,0,false),"explicit year range");
        check(!show(explicit,"tv","","released",0,drama,false,false,0,false),"strict explicit year excludes unknown year");
        check(!show(explicit,"movie","2010","released",0,drama,false,false,0,false),"format exclusion wins");
        check(!show(explicit,"tv","2010","released",0,set("8"),false,false,0,false),"all included genres must match");
        check(!show(explicit,"tv","2010","released",0,set("8","22","12"),false,false,0,false),"excluded genre wins");
        check(!show(explicit,"tv","2010","ongoing",0,drama,false,false,0,false),"explicit status still applies");
        System.out.println("Catalog policy tests OK");
    }
}
