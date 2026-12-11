package io.github.kinkywonder.animebase;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class AniBaseCoreTest {
    private static void check(boolean value,String what){if(!value)throw new AssertionError(what);}
    private static TitleMatch.Candidate<String> item(String id,String original,String...aliases){
        return new TitleMatch.Candidate<>(id,original,Arrays.asList(aliases),id);
    }

    public static void main(String[] args)throws Exception{
        String header="\ufeff#,Русское название,Оригинальное название,Добавлено в избранное,Статус просмотра\r\n";
        List<AnixartCsv.Bookmark> rows=AnixartCsv.read(new StringReader(header
            +"1,\"Тест, \"\"цитата\"\"\nновая строка\",Test,Добавлено,Просмотрено\r\n"
            +"2,\"Тест, \"\"цитата\"\"\nновая строка\",Test,Не добавлено,Просмотрено\r\n"
            +"3,Вторая,Second,Не добавлено,Смотрю\r\n4,Третья,Third,Не добавлено,Брошено\r\n"
            +"5,Четвёртая,Fourth,Не добавлено,Отложено\r\n6,Другая,Other,Не добавлено,Неизвестно\r\n"));
        check(rows.size()==5&&rows.get(0).favorite&&rows.get(0).list==0,"quoted CSV and dedup");
        check(rows.get(0).russian.equals("Тест, \"цитата\"\nновая строка"),"multiline with escaped quotes");
        check(rows.get(1).watching&&rows.get(1).list==1&&rows.get(2).list==3&&rows.get(3).list==2&&rows.get(4).list==-1,"mapped statuses");
        check(AnixartCsv.read(new StringReader(header.replace(',', ';')+"1;Тест;Test;Добавлено;В планах")).size()==1,"semicolon export");
        check(AnixartCsv.read(new StringReader(header+"1,Тест,\"An \"inner\" title\",Добавлено,Просмотрено"))
            .get(0).original.equals("An \"inner\" title"),"Anixart unescaped internal quotes");
        try {AnixartCsv.read(new StringReader(header+"1,\"unfinished"));throw new AssertionError("malformed CSV accepted");}
        catch(IOException expected){}

        check(TitleMatch.normalize("ЁЖ: «Фильм»").equals("еж фильм"),"normalize Russian");
        check(TitleMatch.find("Series 2nd Season","Совсем другое название",Arrays.asList(
            item("1","Series","Мой сериал"),item("2","Series 2nd Season","Мой сериал 2"))).exact.equals("2"),"original name wins despite Russian translation");
        check(TitleMatch.find("Series Two","Сериал 2",Arrays.asList(
            item("1","Series","Сериал"),item("2","Series 2nd Season","Series Two","Сериал 2"))).exact.equals("2"),"catalog aliases");
        check(TitleMatch.find("Series","Другое название",Arrays.asList(item("1","Series"),item("2","Series"))).exact==null,"ambiguous identical titles");
        check(TitleMatch.find("Series Two","Сериал 2",Collections.singletonList(item("2","Series 2nd Season","Сериал 2"))).exact==null,"Russian-only most likely gets reviewed if original disagrees");
        check(TitleMatch.find("Tets Title","Тест",Collections.singletonList(item("3","Test Title"))).exact==null,"fuzzy does not auto-import");

        check("10".equals(TitleMatch.find("Star Light","Свет звезды",Collections.singletonList(
            item("10","Starlight","Свет звезды"))).exact),"spacing confirmed by exact translated title");
        check(TitleMatch.find("Star Light","Свет звезды",Arrays.asList(
            item("10","Starlight","Свет звезды"),item("11","Starlight 2","Свет звезды"))).exact==null,
            "ambiguous translated title needs review");
        check(TitleMatch.find("Star Light","Свет звезды",Collections.singletonList(
            item("12","Starlight 2","Свет звезды"))).exact==null,"never import the sequel by a shared translation");
        check(TitleMatch.find("Star Light","Совсем другое название",Collections.singletonList(
            item("10","Starlight","Свет звезды"))).exact==null,"spacing alone stays manual");

        check(TitleMatch.find("Star Light","Starlight",Collections.singletonList(
            item("10","Starlight"))).exact==null,"same spelling variation in both columns is not independent confirmation");

        check(!CatalogFilters.accepts("ONA","2024",true,2010),"hide ONA");
        check(!CatalogFilters.accepts("tv","2009",true,2010),"hide older year");
        check(CatalogFilters.accepts("tv","2010",true,2010)&&CatalogFilters.accepts("tv","",true,2010),"inclusive year, unknown kept locally");
        int[] ratings={10,8,6,0};
        check(RatingMath.weighted(ratings,10,new int[]{0,1,2,3})==7.6,"weighted rating");
        check(RatingMath.weighted(ratings,10,new int[]{3,2,1,0})==4.4,"priority change recalculates");
        check(RatingMath.weighted(new int[]{0,0,0,0},5,RatingMath.defaults())==0,"all zeros are rated");
        check(!RatingMath.complete(new int[]{-1,2,3,4},5),"incomplete scores");
        check(RatingMath.weighted(new int[]{5,5,5,5},5,new int[]{0,0,1,2})==5,"bad stored order fallback");

        if(args.length>0){
            try(java.io.Reader csv=Files.newBufferedReader(Paths.get(args[0]),StandardCharsets.UTF_8)){
                List<AnixartCsv.Bookmark> privateSample=AnixartCsv.read(csv);
                check(privateSample.stream().noneMatch(r->r.list<0),"private sample statuses");
                System.out.println("Private attachment parsed: "+privateSample.size()+" bookmarks; "+
                    privateSample.stream().filter(r->r.favorite).count()+" favorites.");
            }
        }
        System.out.println("AniBase Core tests passed.");
    }
}
