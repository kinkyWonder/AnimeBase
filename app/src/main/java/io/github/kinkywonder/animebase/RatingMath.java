package io.github.kinkywonder.animebase;

import java.util.Locale;

final class RatingMath {
    static final String[] LABELS={"Сюжет","Персонажи","Визуал","Глубина"};
    static final int COUNT=4;

    private RatingMath() {}
    static int[] defaults(){return new int[]{0,1,2,3};}
    static int[] empty(){return new int[]{-1,-1,-1,-1};}
    static boolean validOrder(int[] order){
        if(order==null||order.length!=COUNT)return false;
        int seen=0;
        for(int n:order){
            if(n<0||n>=COUNT||(seen&(1<<n))!=0)return false;
            seen|=1<<n;
        }
        return true;
    }
    static boolean complete(int[] values,int max){
        if(values==null||values.length!=COUNT||(max!=5&&max!=10))return false;
        for(int value:values)if(value<0||value>max)return false;
        return true;
    }
    static double weighted(int[] values,int max,int[] order){
        if(!complete(values,max))return -1;
        if(!validOrder(order))order=defaults();
        int sum=0;
        for(int i=0;i<COUNT;i++)sum+=values[order[i]]*(COUNT-i);
        return sum/10.0;
    }
    static int convert(int value,int from,int to){
        if(value<0)return -1;
        return Math.max(0,Math.min(to,(int)Math.round((double)value*to/Math.max(1,from))));
    }
    static String label(double score,int max){
        if(score<0)return "Без оценки";
        String n=score==Math.rint(score)?Integer.toString((int)score):String.format(Locale.ROOT,"%.2f",score)
            .replaceAll("0$","").replace('.',',');
        return n+" / "+max;
    }
}
