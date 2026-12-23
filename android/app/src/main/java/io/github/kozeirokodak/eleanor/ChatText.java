package io.github.kozeirokodak.eleanor;

import java.util.regex.Pattern;

/** Display only. Keep the original payload for diagnostics, never feed it back to inference. */
final class ChatText {
    final String body, detail, warning;
    ChatText(String raw) {
        String text=raw, notice="", meta="";
        if(text.startsWith("Online indisponível: ") && text.contains("\n\n")){
            int split=text.indexOf("\n\n");
            notice=text.substring(0,split);
            text=text.substring(split+2);
        }
        if(text.startsWith("Resposta: ") || text.startsWith("Fonte: ")){
            int split=text.indexOf("\n\n"), offset=2;
            if(text.startsWith("Resposta: LOCAL\nMotor final: ") && text.contains("\nFonte: ")){
                int end=text.indexOf('\n',text.indexOf("\nFonte: ")+1);
                if(end>0 && end+1<text.length() && text.charAt(end+1)!='\n'){
                    split=end;offset=1;
                }
            }
            if(split>0){
                meta=text.substring(0,split);
                text=text.substring(split+offset);
                int pss=text.lastIndexOf("\nPSS máximo amostrado:");
                int perf=pss>0?text.lastIndexOf("\n\n",pss):-1;
                if(perf>0 && meta.startsWith("Resposta: LOCAL\n")){
                    meta+=text.substring(perf);text=text.substring(0,perf);
                }
            }
        }
        body=text;detail=meta;warning=notice;
    }
    static final Pattern INLINE=Pattern.compile("\\*\\*([^*\\n]+)\\*\\*|`([^`\\n]+)`");
    static boolean tableRow(String s){
        return s.length()<1024 && s.contains("|") && cells(s).length<=8;
    }
    static boolean tableStart(String header,String separator){
        return tableRow(header) && divider(separator) && cells(header).length==cells(separator).length;
    }
    static boolean tableData(String s,int columns){
        return tableRow(s) && !divider(s) && cells(s).length==columns;
    }
    static boolean divider(String s){
        if(!tableRow(s))return false;
        String[] cols=cells(s);
        for(String col:cols)if(!col.trim().matches(":?-{3,}:?"))return false;
        return cols.length>=2;
    }
    static String[] cells(String s){
        return s.trim().replaceAll("^\\||\\|$","").split("\\|",-1);
    }
}
