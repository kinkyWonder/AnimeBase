package io.github.kinkywonder.animebase;

import java.io.IOException;
import java.io.PushbackReader;
import java.io.Reader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Anixart's UTF-8 bookmark export. No HTML, hyperlinks or formulas are executed. */
final class AnixartCsv {
    static final int MAX_CHARS=2_000_000;
    static final int MAX_ITEMS=2_500;
    static final String FAVORITES="Избранное";

    static final class Bookmark {
        final String russian,original;
        final int list;
        final boolean favorite,watching;
        Bookmark(String ru,String orig,int list,boolean fav,boolean watching) {
            russian=ru;original=orig;this.list=list;favorite=fav;this.watching=watching;
        }
        String title() {return russian.isEmpty()?original:russian;}
    }

    private AnixartCsv() {}

    static List<Bookmark> read(Reader input)throws IOException {
        PushbackReader reader=new PushbackReader(input,1);
        int start=reader.read();
        if(start!=-1&&start!='\ufeff')reader.unread(start);
        // Detect delimiter from the header; a semicolon is common after spreadsheet re-export.
        StringBuilder head=new StringBuilder();int ch;
        while((ch=reader.read())!=-1&&ch!='\r'&&ch!='\n'){
            if(head.length()>=4096)throw new IOException("Слишком длинный заголовок CSV");
            head.append((char)ch);
        }
        char delimiter=head.indexOf(",")>=0?',':head.indexOf(";")>=0?';':'\t';
        List<String> cols=new ArrayList<>();
        for(String c:head.toString().split(String.valueOf(delimiter),-1))cols.add(c.trim().replace("\"","").toLowerCase(Locale.ROOT));
        int ru=cols.indexOf("русское название"), orig=cols.indexOf("оригинальное название");
        int fav=cols.indexOf("добавлено в избранное"), status=cols.indexOf("статус просмотра");
        if((ru<0&&orig<0)||status<0)throw new IOException("Не найден заголовок экспорта Anixart");
        Map<String,Bookmark> unique=new LinkedHashMap<>();
        List<String> cells=new ArrayList<>();StringBuilder cell=new StringBuilder();
        boolean quoted=false,closed=false;
        int count=head.length(),rows=0;
        while(true){
            ch=reader.read();
            if(++count>MAX_CHARS||cell.length()>16000||cells.size()>64)throw new IOException("Слишком большой CSV");
            if(quoted){
                if(ch==-1)throw new IOException("Незакрытые кавычки в CSV");
                if(ch=='"'){
                    int next=reader.read();
                    if(next=='"'){cell.append('"');count++;continue;}
                    // Some Anixart versions publish bare quotes inside a quoted title.
                    if(next!=-1&&next!=delimiter&&next!='\r'&&next!='\n')cell.append('"');
                    else{quoted=false;closed=true;}
                    if(next!=-1)reader.unread(next);
                }else cell.append((char)ch);
                continue;
            }
            if(ch==delimiter||ch=='\r'||ch=='\n'||ch==-1){
                cells.add(cell.toString());cell.setLength(0);closed=false;
                if(ch==delimiter)continue;
                if(cells.size()>1||!cells.get(0).trim().isEmpty()){
                    if(++rows>MAX_ITEMS)throw new IOException("В одном CSV поддерживается до "+MAX_ITEMS+" строк");
                    String r=get(cells,ru),o=get(cells,orig),state=get(cells,status).toLowerCase(Locale.ROOT);
                    boolean favorite="добавлено".equals(get(cells,fav).toLowerCase(Locale.ROOT));
                    int list=status(state);boolean watching=state.equals("смотрю");
                    if(!r.isEmpty()||!o.isEmpty()){
                        String key=TitleMatch.normalize(r)+"\u001f"+TitleMatch.normalize(o);
                        Bookmark prev=unique.get(key);
                        if(prev!=null){
                            favorite|=prev.favorite;
                            if(list<0){list=prev.list;watching=prev.watching;}
                        }
                        unique.put(key,new Bookmark(r,o,list,favorite,watching));
                    }
                }
                cells.clear();
                if(ch==-1)break;
            }else if(closed) {
                if(ch!=' ')throw new IOException("Неожиданный символ после кавычек в CSV");
            }else if(ch=='"'&&cell.length()==0)quoted=true;
            else cell.append((char)ch);
        }
        if(unique.isEmpty())throw new IOException("В CSV нет закладок");
        return new ArrayList<>(unique.values());
    }

    private static String get(List<String> cells,int index){
        return index<0||index>=cells.size()?"":cells.get(index).trim();
    }
    private static int status(String value){
        switch(value){
            case "просмотрено":case "просмотрен":case "посмотрел":case "посмотрено":return 0;
            case "в планах":case "запланировано":case "буду смотреть":case "хочу посмотреть":case "смотрю":return 1;
            case "отложено":case "отложил":return 2;
            case "брошено":case "бросил":case "заброшено":return 3;
            default:return -1;
        }
    }
}
