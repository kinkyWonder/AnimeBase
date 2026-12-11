package io.github.kinkywonder.animebase;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class AniBaseExportTest {
    private static void require(boolean passed,String description){
        if(!passed)throw new AssertionError(description);
    }
    public static void main(String[] args)throws Exception{
        AniBaseExport.Row score=new AniBaseExport.Row("Герой, \"Фильм\" 🐉","Просмотрено",
            new BigDecimal("8.25"),10,new int[]{10,0,-1,6},"=1+1","Не понравилось\nФинал",
            "2026-12-11",Arrays.asList("Кино, драма","Избранное"));
        AniBaseExport.Row unrated=new AniBaseExport.Row("Без оценки","В планах",
            null,5,new int[]{-1,-1,-1,-1},null,null,null,Collections.emptyList());
        List<AniBaseExport.Row> rows=Arrays.asList(score,unrated);
        boolean[] axes={true,true,false,true};

        String minimal=AniBaseExport.write(rows,false,false,new boolean[4],false,false,false);
        require(minimal.equals("{\"title\":\"Герой, \\\"Фильм\\\" 🐉\",\"list\":\"Просмотрено\"}\n"
            +"{\"title\":\"Без оценки\",\"list\":\"В планах\"}\n"),"minimal JSONL retains old default keys");
        String allJson=AniBaseExport.write(rows,false,true,axes,true,true,true);
        require(allJson.contains("\"rating\":{\"value\":8.25,\"max\":10}"),"JSONL has a numeric decimal rating");
        require(allJson.contains("\"aspects\":{\"plot\":10,\"characters\":0,\"depth\":6}"),"zero rating is not missing");
        require(allJson.contains("\"rating\":null,\"aspects\":{\"plot\":null,\"characters\":null,\"depth\":null},\"aspects_max\":null"),"unrated uses null");
        require(allJson.contains("\"liked\":\"=1+1\""),"JSONL keeps formula-looking text verbatim");
        require(allJson.contains("\"disliked\":\"Не понравилось\\nФинал\""),"multiline note stays in one JSON line");
        String allCsv=AniBaseExport.write(rows,true,true,axes,true,true,true);
        require(allCsv.startsWith("title,list,rating,rating_max,plot,characters,depth,aspects_max,liked,disliked,watched_on,collections\r\n"),
            "CSV preserves stable column order");
        require(allCsv.contains("\"'=1+1\""),"CSV neutralizes formulas in text");
        require(allCsv.contains("\"Герой, \"\"Фильм\"\" 🐉\""),"CSV escapes quotes and commas");
        String visualOnly=AniBaseExport.write(rows,false,false,new boolean[]{false,false,true,false},false,false,false);
        require(visualOnly.contains("\"aspects\":{\"visual\":null}")&&!visualOnly.contains("\"rating\""),"criteria are independent from overall");
        require(AniBaseExport.write(Collections.emptyList(),true,true,axes,true,true,true).isEmpty(),"empty export");
        boolean[] lists={true,false,true,false};
        require(AniBaseExport.eligible(0,false,false,false,false,lists),"selected visible normal");
        require(!AniBaseExport.eligible(1,false,false,true,true,lists),"non-selected list");
        require(!AniBaseExport.eligible(0,true,false,true,true,lists),"hidden entry");
        require(!AniBaseExport.eligible(0,false,true,true,false,lists),"adult content needs explicit export opt-in");
        require(!AniBaseExport.eligible(0,false,true,false,true,lists),"adult filter is respected");
        require(AniBaseExport.eligible(0,false,true,true,true,lists),"adult export explicitly allowed");

        if(args.length>0){
            Path directory=Path.of(args[0]);
            Files.createDirectories(directory);
            Files.write(directory.resolve("test.csv"),allCsv.getBytes(StandardCharsets.UTF_8));
            Files.write(directory.resolve("test.jsonl"),allJson.getBytes(StandardCharsets.UTF_8));
        }
    }
}
