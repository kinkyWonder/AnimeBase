package io.github.kinkywonder.animebase;

import java.util.Collection;
import java.util.Locale;

final class CatalogPolicy {
    private CatalogPolicy(){}
    static boolean visible(CatalogQuery query,String kind,String year,String status,int episodesAired,
        Collection<String> genres,boolean hidden,boolean adult,int list,boolean adultEnabled,
        boolean hideOna,int minYear,int suppressedListsMask){
        if(hidden||adult!=query.adultOnly||(adult&&!adultEnabled))return false;
        String requested=query.requestedStatus();
        if(!requested.isEmpty()&&!requested.equalsIgnoreCase(status))return false;
        if(query.feed==CatalogQuery.Feed.ANNOUNCEMENTS&&episodesAired>0)return false;
        String normalized=kind==null?"":kind.toLowerCase(Locale.ROOT);
        if(!query.includeKinds.isEmpty()&&!query.includeKinds.contains(normalized))return false;
        if(query.excludeKinds.contains(normalized))return false;
        if(genres==null&& !query.includeGenres.isEmpty())return false;
        // Selected include genres must all be present; any excluded tag rejects the result.
        if(genres!=null&&!genres.containsAll(query.includeGenres))return false;
        if(genres!=null)for(String genre:query.excludeGenres)if(genres.contains(genre))return false;
        int value=CatalogFilters.year(year);
        if((query.fromYear>0&&(value==0||value<query.fromYear))||
           (query.toYear>0&&(value==0||value>query.toYear)))return false;
        if(query.curated()){
            if(!CatalogFilters.accepts(normalized,year,hideOna,minYear))return false;
            if(list>=0&&list<4&&(suppressedListsMask&(1<<list))!=0)return false;
        }
        return true;
    }
    static boolean libraryVisible(boolean adult,boolean adultEnabled){return !adult||adultEnabled;}
}
