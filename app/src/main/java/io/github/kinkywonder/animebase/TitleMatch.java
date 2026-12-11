package io.github.kinkywonder.animebase;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Conservative automatic matching; near matches are offered for manual review only. */
final class TitleMatch {
    private TitleMatch() {}

    static String normalize(String s) {
        if(s==null)return "";
        String v=Normalizer.normalize(s,Normalizer.Form.NFKD).toLowerCase(Locale.ROOT)
            .replaceAll("(\\p{IsLatin})\\p{M}+","$1");
        return Normalizer.normalize(v,Normalizer.Form.NFC).replace('ё','е')
            .replaceAll("['’ʼ]","").replaceAll("[^\\p{L}\\p{N}]+"," ").trim();
    }

    static String lookupForm(String title){return normalize(title);}

    static String lookupPrefix(String title){
        if(title==null)return "";
        String[] parts=title.trim().split("[:：]|\\s+[–—-]\\s+|\\s*[\\[(【（]",2);
        if(parts.length<2)return "";
        String prefix=lookupForm(parts[0]);
        // A short franchise word alone is too broad; do not generate it.
        return prefix.length()>=6?prefix:"";
    }

    static final class Candidate<T> {
        final String id,primary;
        final List<String> names;
        final T item;
        Candidate(String id,String primary,List<String> names,T item){
            this.id=id;this.primary=primary;this.names=names;this.item=item;
        }
    }

    static final class Match<T> {
        final T exact;
        final List<T> suggestions;
        final boolean corroborated;
        Match(T exact,List<T> suggestions,boolean corroborated){
            this.exact=exact;this.suggestions=suggestions;this.corroborated=corroborated;
        }
    }

    private static final class Ranked<T> {
        final Candidate<T> candidate;
        final int original,russian;
        Ranked(Candidate<T> c,int o,int r){candidate=c;original=o;russian=r;}
        int score(){return original>=100?1000+original*2+russian:russian>=100?500+russian+original:Math.max(original,russian);}
    }

    static <T> Match<T> find(String original,String russian,List<Candidate<T>> candidates){
        String org=normalize(original),rus=normalize(russian);
        Map<String,Candidate<T>> unique=new LinkedHashMap<>();
        for(Candidate<T> c:candidates)if(!c.id.isEmpty())unique.merge(c.id,c,(first,extra)->{
            List<String> names=new ArrayList<>(first.names);
            names.add(extra.primary);names.addAll(extra.names);
            return new Candidate<>(first.id,first.primary,names,first.item);
        });
        List<Ranked<T>> ranked=new ArrayList<>();
        for(Candidate<T> c:unique.values()){
            String primary=normalize(c.primary);
            int o=score(org,primary,true),r=score(rus,primary,false);
            for(String name:c.names){
                String v=normalize(name);o=Math.max(o,score(org,v,false));r=Math.max(r,score(rus,v,false));
            }
            if(o>0||r>0)ranked.add(new Ranked<>(c,o,r));
        }
        ranked.sort(Comparator.comparingInt(Ranked<T>::score).reversed());
        List<T> suggestions=new ArrayList<>();
        for(Ranked<T> row:ranked)if(suggestions.size()<8)suggestions.add(row.candidate.item);
        T exact=null;
        boolean corroborated=false;
        if(!ranked.isEmpty()){
            Ranked<T> top=ranked.get(0);
            // Splits such as "Star Light"/"Starlight" are safe to confirm only
            // when the second, independent official title is an exact match too.
            boolean compactConfirmed=top.original==92&&top.russian>=100&&
                !org.replace(" ","").equals(rus.replace(" ",""));
            boolean conflict=false;
            for(int i=1;i<ranked.size();i++){
                Ranked<T> other=ranked.get(i);
                if(compactConfirmed&&(other.original>=92||other.russian>=100))conflict=true;
                if(top.original>=100&&other.original>=100){
                    // Two works share the export's original title. Russian must uniquely corroborate.
                    if(top.russian<100||other.russian>=100)conflict=true;
                }else if(top.original<100&&top.russian>=100&&other.russian>=100)conflict=true;
                else if(top.original>=100&&top.russian<100&&other.russian>=100)conflict=true;
            }
            // When an original name is provided, a Russian-only match is a suggestion, not a confirmed sequel.
            if(!conflict&&(top.original>=100||compactConfirmed||(org.isEmpty()&&top.russian>=100))){
                exact=top.candidate.item;
                // For a compact original, still search the translated title separately:
                // that request may expose another season sharing its translation.
                corroborated=top.original>=100&&top.russian>=100;
            }
        }
        return new Match<>(exact,suggestions,corroborated);
    }

    private static int score(String query,String candidate,boolean primary){
        if(query.isEmpty()||candidate.isEmpty())return 0;
        if(query.equals(candidate))return primary?105:100;
        // Transliteration often differs only by punctuation or spaces. Still manual to avoid collisions.
        String a=query.replace(" ",""),b=candidate.replace(" ","");
        if(a.equals(b)&&a.length()>=5)return 92;
        boolean sameDigits=digits(a).equals(digits(b));
        if(a.length()>=6&&b.length()>=6&&sameDigits){
            int limit=Math.min(3,Math.max(1,Math.min(a.length(),b.length())/10));
            if(Math.abs(a.length()-b.length())<=limit){
                int edits=distance(a,b);
                if(edits<=limit)return 85-5*edits;
            }
        }
        // Useful for translated names with a different qualifier or subtitle.
        // Never high enough for automatic import, especially across seasons.
        Set<String> qWords=new HashSet<>(Arrays.asList(query.split(" ")));
        Set<String> cWords=new HashSet<>(Arrays.asList(candidate.split(" ")));
        int shorter=Math.min(qWords.size(),cWords.size());
        qWords.retainAll(cWords);
        if(shorter>=2&&qWords.size()>=2&&2*qWords.size()>=shorter)
            return sameDigits?65:45;
        return 0;
    }

    private static String digits(String s){return s.replaceAll("[^0-9]+"," ").trim();}
    private static int distance(String a,String b){
        int[] old=new int[b.length()+1],next=new int[b.length()+1];
        for(int j=0;j<=b.length();j++)old[j]=j;
        for(int i=1;i<=a.length();i++){
            next[0]=i;
            for(int j=1;j<=b.length();j++)next[j]=Math.min(Math.min(next[j-1]+1,old[j]+1),old[j-1]+(a.charAt(i-1)==b.charAt(j-1)?0:1));
            int[] tmp=next;next=old;old=tmp;
        }
        return old[b.length()];
    }
}
