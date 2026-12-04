package io.github.kozeirokodak.eleanor;
import java.net.URI;
import java.util.Locale;
/** Read-only, public Markdown source adapters. Pin GitHub documents to full commits.
 * Never accept arbitrary repository paths, hosts, query strings or credentials.
 */
final class EvidenceSourcePolicy {
    private EvidenceSourcePolicy(){}
    static String canonical(String raw){
        try{
            URI u=new URI(raw);String host=u.getHost(),p=u.getRawPath();
            if(!"https".equals(u.getScheme())||host==null||p==null||u.getUserInfo()!=null||u.getPort()!=-1||u.getRawQuery()!=null||u.getRawFragment()!=null)return "";
            host=host.toLowerCase(Locale.ROOT);
            if(host.equals("supabase.com")&&p.matches("/docs/(?:reference|guides)/[a-zA-Z0-9_-]+(?:/[a-zA-Z0-9_-]+)*(?:\\.md)?"))return "https://supabase.com"+(p.endsWith(".md")?p:p+".md");
            if(!host.equals("github.com")&&!host.equals("raw.githubusercontent.com"))return "";
            String[] a=p.split("/",-1);int sha=host.equals("github.com")?4:3;
            if(a.length<=sha+1||a[0].length()!=0||!a[sha].matches("[a-f0-9]{40}")||(sha==4&&!"blob".equals(a[3])))return "";
            String repo=a[1]+"/"+a[2];
            if(!repo.equals("ggml-org/llama.cpp")&&!repo.equals("ggml-org/whisper.cpp")&&!repo.equals("alphacep/vosk-api")&&!repo.equals("github/docs")&&!repo.equals("supabase/supabase"))return "";
            StringBuilder path=new StringBuilder();
            for(int i=sha+1;i<a.length;i++){if(!a[i].matches("[A-Za-z0-9_-]+(?:\\.[A-Za-z0-9_-]+)*"))return "";if(i>sha+1)path.append('/');path.append(a[i]);}
            String doc=path.toString();
            if(!doc.endsWith(".md")||!(doc.equals("README.md")||doc.startsWith("docs/")||doc.startsWith("content/")||doc.startsWith("apps/docs/")))return "";
            return "https://raw.githubusercontent.com/"+repo+"/"+a[sha]+"/"+doc;
        }catch(Exception e){return "";}
    }
    static String label(String url){
        if(url.startsWith("https://supabase.com/"))return "Documentação oficial Supabase";
        if(url.startsWith("https://raw.githubusercontent.com/")){String[] a=URI.create(url).getPath().split("/");return "Documento público "+a[1]+"/"+a[2]+" @ "+a[3].substring(0,12);}
        return "Fonte não identificada";
    }
}
