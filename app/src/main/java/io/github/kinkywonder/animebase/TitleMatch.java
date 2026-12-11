package io.github.kinkywonder.animebase;

import java.text.Normalizer;
import java.util.ArrayList;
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
        Match(T exact,List<T> suggestions){this.exact=exact;this.suggestions=suggestions;}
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
        for(Candidate<T> c:candidates)if(!c.id.isEmpty())unique.putIfAbsent(c.id,c);
        List<Ranked<T>> ranked=new ArrayList<>();
        for(Candidate<T> c:unique.values()){
            String primary=normalize(c.primary);
            int o=score(org,primary,true),r=score(rus,primary,false);
            for(String name:c.names){
                String v=normalize(name);o=Math.max(o,score(org,v,false));r=Math.max(r,score(rus,v,false));
            }
            ranked.add(new Ranked<>(c,o,r));
        }
        ranked.sort(Comparator.comparingInt(Ranked<T>::score).reversed());
        List<T> suggestions=new ArrayList<>();
        for(Ranked<T> row:ranked)if(suggestions.size()<8)suggestions.add(row.candidate.item);
        T exact=null;
        if(!ranked.isEmpty()){
            Ranked<T> top=ranked.get(0);
            boolean conflict=false;
            for(int i=1;i<ranked.size();i++){
                Ranked<T> other=ranked.get(i);
                if(top.original>=100&&other.original>=100){
                    // Two works share the export's original title. Russian must uniquely corroborate.
                    if(top.russian<100||other.russian>=100)conflict=true;
                }else if(top.original<100&&top.russian>=100&&other.russian>=100)conflict=true;
                else if(top.original>=100&&top.russian<100&&other.russian>=100)conflict=true;
            }
            // When an original name is provided, a Russian-only match is a suggestion, not a confirmed sequel.
            if(!conflict&&(top.original>=100||(org.isEmpty()&&top.russian>=100)))exact=top.candidate.item;
        }
        return new Match<>(exact,suggestions);
    }

    private static int score(String query,String candidate,boolean primary){
        if(query.isEmpty()||candidate.isEmpty())return 0;
        if(query.equals(candidate))return primary?105:100;
        // Transliteration often differs only by punctuation or spaces. Still manual to avoid collisions.
        String a=query.replace(" ",""),b=candidate.replace(" ","");
        if(a.equals(b)&&a.length()>=5)return 92;
        if(a.length()<6||b.length()<6||!digits(a).equals(digits(b)))return 0;
        int limit=Math.min(3,Math.max(1,Math.min(a.length(),b.length())/10));
        if(Math.abs(a.length()-b.length())>limit)return 0;
        int edits=distance(a,b);
        return edits<=limit?85-5*edits:0;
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
