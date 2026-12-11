package io.github.kinkywonder.animebase;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Stable UTF-8-ready CSV/JSONL output, independent of Android storage UI. */
final class AniBaseExport {
    static final String[] AXES={"plot","characters","visual","depth"};

    static final class Row {
        final String title,list,liked,disliked,watchedOn;
        final BigDecimal rating;
        final int max;
        final int[] axes;
        final List<String> collections;

        Row(String title,String list,BigDecimal rating,int max,int[] axes,
                String liked,String disliked,String watchedOn,List<String> collections){
            this.title=title;this.list=list;this.rating=rating;this.max=max;
            this.axes=axes==null?new int[0]:axes.clone();
            this.liked=liked;this.disliked=disliked;this.watchedOn=watchedOn;
            this.collections=collections==null?Collections.emptyList():new ArrayList<>(collections);
        }

        Integer aspect(int i){return i<axes.length&&axes[i]>=0&&axes[i]<=max?axes[i]:null;}
        boolean hasAspect(){
            for(int i=0;i<AXES.length;i++)if(aspect(i)!=null)return true;
            return false;
        }
    }

    private AniBaseExport() {}

    // Catalog hiding is intentionally not an input: selected personal lists stay exportable.
    static boolean eligible(int list,boolean adult,boolean adultEnabled,
            boolean includeAdult,boolean[] lists){
        return list>=0&&list<lists.length&&lists[list]&&(!adult||adultEnabled&&includeAdult);
    }

    static String write(List<Row> rows,boolean csv,boolean rating,boolean[] axes,
            boolean comments,boolean date,boolean collections){
        if(rows.isEmpty())return "";
        List<String> fields=new ArrayList<>();
        fields.add("title");fields.add("list");
        if(rating){
            fields.add("rating");
            if(csv)fields.add("rating_max");
        }
        boolean aspects=false;
        for(int i=0;i<AXES.length;i++)if(enabled(axes,i)){
            aspects=true;
            if(csv)fields.add(AXES[i]);
        }
        if(aspects){
            if(!csv)fields.add("aspects");
            fields.add("aspects_max");
        }
        if(comments){fields.add("liked");fields.add("disliked");}
        if(date)fields.add("watched_on");
        if(collections)fields.add("collections");

        StringBuilder out=new StringBuilder();
        if(csv){
            for(int i=0;i<fields.size();i++){
                if(i>0)out.append(',');
                out.append(fields.get(i));
            }
            out.append("\r\n");
        }
        for(Row row:rows){
            String total=decimal(row.rating);
            List<String> values=new ArrayList<>();
            values.add(text(row.title,csv));values.add(text(row.list,csv));
            if(rating){
                if(csv){values.add(total);values.add(total==null?null:Integer.toString(row.max));}
                else values.add(total==null?"null":"{\"value\":"+total+",\"max\":"+row.max+"}");
            }
            if(aspects){
                StringBuilder details=new StringBuilder("{");
                boolean first=true;
                for(int i=0;i<AXES.length;i++)if(enabled(axes,i)){
                    Integer value=row.aspect(i);
                    if(csv)values.add(value==null?null:value.toString());
                    else{
                        if(!first)details.append(',');
                        first=false;
                        details.append(json(AXES[i])).append(':').append(value);
                    }
                }
                if(!csv)values.add(details.append('}').toString());
                values.add(row.hasAspect()?Integer.toString(row.max):csv?null:"null");
            }
            if(comments){values.add(text(nonempty(row.liked),csv));values.add(text(nonempty(row.disliked),csv));}
            if(date)values.add(text(nonempty(row.watchedOn),csv));
            if(collections){
                StringBuilder list=new StringBuilder("[");
                for(int i=0;i<row.collections.size();i++){
                    if(i>0)list.append(',');
                    list.append(json(row.collections.get(i)));
                }
                values.add(list.append(']').toString());
            }
            if(!csv)out.append('{');
            for(int i=0;i<values.size();i++){
                if(i>0)out.append(',');
                String value=values.get(i);
                if(csv)out.append(csv(value));
                else out.append(json(fields.get(i))).append(':').append(value==null?"null":value);
            }
            out.append(csv?"\r\n":"}\n");
        }
        return out.toString();
    }

    private static boolean enabled(boolean[] axes,int i){return axes!=null&&i<axes.length&&axes[i];}
    private static String nonempty(String s){return s==null||s.trim().isEmpty()?null:s;}
    private static String decimal(BigDecimal value){
        return value==null?null:value.stripTrailingZeros().toPlainString();
    }

    private static String text(String value,boolean csv){
        if(!csv)return json(value);
        if(value==null||value.isEmpty())return value;
        // Quoting alone does not stop spreadsheets from evaluating formula-looking text.
        int first=0;
        while(first<value.length()&&(Character.isWhitespace(value.charAt(first))||value.charAt(first)=='\ufeff'))first++;
        if(value.charAt(0)=='\t'||value.charAt(0)=='\r'||value.charAt(0)=='\n'
            ||first<value.length()&&"=+-@".indexOf(value.charAt(first))>=0)return "'"+value;
        return value;
    }

    private static String csv(String value){
        if(value==null||value.isEmpty())return "";
        return "\""+value.replace("\"","\"\"")+"\"";
    }

    private static String json(String value){
        if(value==null)return "null";
        StringBuilder out=new StringBuilder("\"");
        for(int i=0;i<value.length();i++){
            char ch=value.charAt(i);
            switch(ch){
                case '"':out.append("\\\"");break;
                case '\\':out.append("\\\\");break;
                case '\b':out.append("\\b");break;
                case '\f':out.append("\\f");break;
                case '\n':out.append("\\n");break;
                case '\r':out.append("\\r");break;
                case '\t':out.append("\\t");break;
                default:
                    if(ch<32||ch==0x2028||ch==0x2029||
                        Character.isHighSurrogate(ch)&&(i+1==value.length()||!Character.isLowSurrogate(value.charAt(i+1)))||
                        Character.isLowSurrogate(ch)&&(i==0||!Character.isHighSurrogate(value.charAt(i-1)))){
                        out.append("\\u");
                        for(int shift=12;shift>=0;shift-=4)out.append(Character.forDigit(ch>>shift&15,16));
                    }else out.append(ch);
            }
        }
        return out.append('"').toString();
    }
}
