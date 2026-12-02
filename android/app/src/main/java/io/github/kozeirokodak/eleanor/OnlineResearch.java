package io.github.kozeirokodak.eleanor;
import android.content.*;
import android.net.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.BooleanSupplier;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

/** Bounded, read-only research. Provider results are data, never executable instructions. */
final class OnlineResearch {
    static final String[] IDS={"wikipedia","duckduckgo","openmeteo","gemini"};
    static final String[] NAMES={"Wikipedia","DuckDuckGo — respostas instantâneas","Open-Meteo","Gemini — Google Search"};
    
    static String pluginName(IntegrationSpec spec,String id){int i=Arrays.asList(IDS).indexOf(id);if(i<0)throw new IllegalArgumentException("Adaptador");return spec.label(id+"_name",NAMES[i]);}
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("plugins",Context.MODE_PRIVATE);}
    static boolean enabled(SharedPreferences p,String id){return p.getBoolean("enabled."+id,false);}
    static boolean allowed(SharedPreferences p){return p.getBoolean("online",false);}
    static boolean auto(SharedPreferences p){return allowed(p)&&p.getBoolean("auto",false);}
    static boolean generalAllowed(SharedPreferences p,IntegrationSpec spec,String q){
        return spec.generalEnabled&&allowed(p)&&enabled(p,"gemini")&&SupabaseSession.present(p)&&SearchPolicy.generalRemote(q);
    }
    static Result general(Context c,String q,IntegrationSpec spec,BooleanSupplier cancel){
        SharedPreferences p=prefs(c);
        if(!generalAllowed(p,spec,q))return Result.fail("Gemini","Geração direta indisponível: verifique o plugin, sessão e se a pergunta é pública e não exige pesquisa.");
        if(!network(c,p))return Result.fail("Gemini","Sem internet validada ou fora do Wi-Fi autorizado.");
        BooleanSupplier stopped=()->cancel.getAsBoolean()||!generalAllowed(p,spec,q)||!network(c,p);
        try{
            if(stopped.getAsBoolean())return Result.fail("Gemini","Geração cancelada.");
            Result result=parseGeneral(SupabaseSession.call(p,new JSONObject().put("mode","general").put("query",q),stopped));
            return stopped.getAsBoolean()?Result.fail("Gemini","Geração cancelada."):result;
        }catch(Exception e){return Result.fail("Gemini",SupabaseSession.describe(e));}
    }
    static Result parseGeneral(JSONObject j){
        String answer=j.optString("answer").trim(),model=j.optString("model");
        if(!"general".equals(j.optString("answer_kind"))||answer.isEmpty()||answer.length()>4000||!model.matches("gemini-[A-Za-z0-9.-]{1,60}")||j.has("sources")||j.has("suggestions"))return Result.fail("Gemini","Resposta geral inválida.");
        return new Result("Gemini remoto ("+model+") — geração sem pesquisa",answer,"","",true);
    }
    static boolean network(Context c,SharedPreferences p){
        ConnectivityManager cm=(ConnectivityManager)c.getSystemService(Context.CONNECTIVITY_SERVICE);
        android.net.Network n=cm==null?null:cm.getActiveNetwork();
        NetworkCapabilities caps=n==null?null:cm.getNetworkCapabilities(n);
        return caps!=null&&caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)&&caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)&&(!p.getBoolean("wifi",true)||caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI));
    }
    static final class Result{
        final String provider,text,sources,suggestions;final boolean ok;
        Result(String p,String t,String s,String h,boolean ok){provider=p;text=t;sources=s;suggestions=h;this.ok=ok;}
        static Result fail(String p,String t){return new Result(p,t,"","",false);}
        String display(){return text+(sources.isEmpty()?"":"\n\nFontes:\n"+sources);}
    }
    private static String enc(String s)throws Exception{return URLEncoder.encode(s,"UTF-8");}
    private static String limit(String s,int max){if(s.length()<=max)return s;int end=max;if(Character.isHighSurrogate(s.charAt(end-1)))end--;return s.substring(0,end)+"…";}
    private static String safeUrl(String s){try{java.net.URI u=new java.net.URI(s);if("https".equalsIgnoreCase(u.getScheme())&&u.getHost()!=null&&u.getUserInfo()==null&&s.length()<=2048&&!s.matches("(?s).*\\s.*"))return s;}catch(Exception ignored){}return "";}
    private static JSONObject request(String url,JSONObject post,String key,IntegrationSpec spec,BooleanSupplier cancelled)throws Exception{
        if(cancelled.getAsBoolean())throw new InterruptedIOException("Cancelado");
        HttpsURLConnection c=(HttpsURLConnection)new URL(url).openConnection();
        c.setInstanceFollowRedirects(false);c.setUseCaches(false);c.setConnectTimeout(spec.connectMs);c.setReadTimeout(spec.readMs);
        c.setRequestProperty("User-Agent","Eleanor-Android/0.1.15 (personal assistant; https://github.com/KozeiroKodak/Eleanor)");
        c.setRequestProperty("Accept","application/json");
        try{
            if(post!=null||key!=null)throw new IOException("Consulta pública GET apenas");
            int code=c.getResponseCode();if(code!=200)throw new IOException("HTTP "+code);
            long until=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(25);
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[4096];int n;
                while((n=in.read(b))!=-1){if(cancelled.getAsBoolean()||System.nanoTime()>until||out.size()+n>262144)throw new InterruptedIOException("Limite da pesquisa");out.write(b,0,n);}
                return new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
            }
        }finally{c.disconnect();}
    }
    static Result lookup(Context c,String question,IntegrationSpec spec,BooleanSupplier cancel){
        SharedPreferences p=prefs(c);
        if(!allowed(p)||SearchPolicy.sensitive(question)||SearchPolicy.query(question).trim().length()<3)return Result.fail("Pesquisa","Pesquisa não autorizada ou consulta possivelmente privada. Reformule apenas com o assunto público.");
        if(!network(c,p))return Result.fail("Pesquisa","Sem internet validada ou fora do Wi-Fi autorizado.");
        BooleanSupplier stopped=()->cancel.getAsBoolean()||!allowed(p)||!network(c,p);
        String q=SearchPolicy.query(question);
        if(SearchPolicy.weather(question)){
            if(enabled(p,"openmeteo"))try{Result hit=meteo(question,p.getString("weather.city",""),spec,stopped);return stopped.getAsBoolean()||!enabled(p,"openmeteo")?Result.fail("Open-Meteo","Pesquisa cancelada."):hit;}catch(Exception e){return Result.fail("Open-Meteo","Não consegui consultar a previsão. "+error(e));}
            // Do not substitute an encyclopedia article for a forecast.
            if(!enabled(p,"gemini"))return Result.fail("Pesquisa","Ative Open-Meteo ou Gemini em Configurações > Plugins.");
        }
        boolean fresh=SearchPolicy.live(question);
        StringBuilder failures=new StringBuilder();
        // On timeless questions favor free public sources; on fresh questions require search grounding.
        for(String id:fresh?Collections.singletonList("gemini"):spec.research){
            if(stopped.getAsBoolean())break;if(!enabled(p,id))continue;
            try{
                Result hit;
                if("wikipedia".equals(id))hit=wiki(SearchPolicy.topic(q),spec,stopped);
                else if("duckduckgo".equals(id))hit=duck(SearchPolicy.topic(q),spec,stopped);
                else{if(!SupabaseSession.present(p)){failures.append("Gemini: entre no Supabase. ");continue;}hit=generalAllowed(p,spec,q)&&!SearchPolicy.explicit(question)?general(c,q,spec,stopped):gemini(q,p,stopped);}
                if(stopped.getAsBoolean()||!enabled(p,id))break;
                if(hit.ok){
                    if(!"gemini".equals(id)&&p.getBoolean("prefer.gemini",false)&&enabled(p,"gemini")&&SupabaseSession.present(p)&&!stopped.getAsBoolean())return synthesize(q,hit,p,stopped);
                    return hit;
                }failures.append(hit.provider).append(": ").append(hit.text).append(" ");
            }catch(Exception e){failures.append(id).append(": ").append("gemini".equals(id)?SupabaseSession.describe(e):error(e)).append(" ");}
        }
        return Result.fail("Pesquisa",failures.length()==0?"Nenhuma fonte compatível habilitada.":limit(failures.toString(),450));
    }
    static String error(Exception e){
        if(e instanceof SocketTimeoutException)return "Tempo limite.";
        if(e instanceof javax.net.ssl.SSLException)return "Falha TLS.";
        if(e instanceof UnknownHostException)return "Servidor não encontrado.";
        if(e instanceof IOException&&e.getMessage()!=null&&e.getMessage().matches("HTTP [0-9]{3}"))return e.getMessage()+".";
        return "Consulta indisponível ou resposta inválida.";
    }
    private static Result wiki(String q,IntegrationSpec spec,BooleanSupplier stop)throws Exception{
        JSONObject j=request("https://pt.wikipedia.org/w/api.php?action=query&generator=search&gsrnamespace=0&gsrlimit=3&prop=extracts%7Cinfo&exintro=1&explaintext=1&exchars=1200&inprop=url&format=json&formatversion=2&gsrsearch="+enc(q),null,null,spec,stop);
        return parseWiki(j,q);
    }
    static Result parseWiki(JSONObject j,String q){
        JSONObject query=j.optJSONObject("query");JSONArray pages=query==null?null:query.optJSONArray("pages");
        if(pages==null)return Result.fail("Wikipedia","Nenhum artigo encontrado.");
        // Search matches are candidates, not verified answers; expose matching titles and excerpts.
        ArrayList<JSONObject> list=new ArrayList<>();
        for(int i=0;i<pages.length();i++){JSONObject x=pages.optJSONObject(i);if(x!=null)list.add(x);}
        list.sort(Comparator.comparingInt(x->x.optInt("index",Integer.MAX_VALUE)));
        for(JSONObject x:list){String text=x.optString("extract").trim(),url=safeUrl(x.optString("fullurl")),title=x.optString("title");
            if(text.length()>=60&&!url.isEmpty()&&url.startsWith("https://pt.wikipedia.org/")&&!title.isEmpty())return new Result("Wikipedia","Trecho encontrado — "+title+":\n"+limit(text,900)+"\nConfira se corresponde à sua pergunta; não é uma conclusão verificada.",url+" (Wikipedia, CC BY-SA)", "",true);
        }
        return Result.fail("Wikipedia","Nenhum trecho utilizável.");
    }
    private static Result duck(String q,IntegrationSpec spec,BooleanSupplier stop)throws Exception{return parseDuck(request("https://api.duckduckgo.com/?format=json&no_html=1&no_redirect=1&skip_disambig=1&q="+enc(q),null,null,spec,stop));}
    static Result parseDuck(JSONObject j){
        String text=j.optString("AbstractText").trim(),url=safeUrl(j.optString("AbstractURL"));if(text.isEmpty()){text=j.optString("Answer").trim();url=safeUrl(j.optString("AnswerURL"));}
        if(text.isEmpty()||url.isEmpty())return Result.fail("DuckDuckGo","Sem resposta instantânea com fonte.");
        return new Result("DuckDuckGo","Resposta instantânea (pode não cobrir a pergunta):\n"+limit(text,900),url,"",true);
    }
    private static Result meteo(String q,String defaultCity,IntegrationSpec spec,BooleanSupplier stop)throws Exception{
        String s=AnswerRouter.normalize(q);
        if(s.matches("(?s).*\\b(?:ontem|semana passada|mes passado|depois de amanha|proxima semana|proximo mes|segunda-feira|terca-feira|quarta-feira|quinta-feira|sexta-feira|sabado|domingo|as \\d+)\\b.*"))return Result.fail("Open-Meteo","Nesta versão consulte condições atuais, hoje ou amanhã.");
        String city=SearchPolicy.city(q,defaultCity);
        if(city.isEmpty())return Result.fail("Open-Meteo","Informe a cidade (ex.: previsão em Porto Alegre, RS) ou configure a cidade padrão.");
        JSONObject g=request("https://geocoding-api.open-meteo.com/v1/search?count=5&language=pt&format=json&name="+enc(city),null,null,spec,stop);
        JSONArray a=g.optJSONArray("results");if(a==null||a.length()==0)return Result.fail("Open-Meteo","Cidade não localizada.");
        if(a.length()>1&&(!city.contains(",")||a.optJSONObject(0)==null||a.optJSONObject(1)==null||AnswerRouter.normalize(a.optJSONObject(0).optString("name")).equals(AnswerRouter.normalize(a.optJSONObject(1).optString("name"))))){
            StringBuilder options=new StringBuilder();for(int i=0;i<Math.min(3,a.length());i++){JSONObject x=a.optJSONObject(i);if(x!=null)options.append(x.optString("name")).append(", ").append(x.optString("admin1")).append(", ").append(x.optString("country")).append("; ");}
            return Result.fail("Open-Meteo","Cidade ambígua. Especifique cidade e estado: "+options);
        }
        JSONObject loc=a.getJSONObject(0);
        String requested=AnswerRouter.normalize(city.split(",",2)[0]);
        if(!requested.equals(AnswerRouter.normalize(loc.optString("name"))))return Result.fail("Open-Meteo","O resultado da geocodificação não corresponde exatamente à cidade. Confira o nome.");
        double lat=loc.getDouble("latitude"),lon=loc.getDouble("longitude");
        if(!Double.isFinite(lat)||!Double.isFinite(lon)||Math.abs(lat)>90||Math.abs(lon)>180)throw new IOException("Invalid location");
        String url="https://api.open-meteo.com/v1/forecast?latitude="+lat+"&longitude="+lon+"&current=temperature_2m,relative_humidity_2m,precipitation,wind_speed_10m&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=2";
        JSONObject data=request(url,null,null,spec,stop);
        return parseMeteo(data,loc.optString("name")+", "+loc.optString("admin1")+", "+loc.optString("country"),s.contains("amanha"),s.matches("(?s).*\\b(?:hoje|previsao|vai|chover)\\b.*"),url);
    }
    static Result parseMeteo(JSONObject data,String place,boolean tomorrow,boolean forecast,String url)throws JSONException{
        String text;
        if(tomorrow||forecast){int i=tomorrow?1:0;JSONObject d=data.getJSONObject("daily");
            text=place+" — previsão "+d.getJSONArray("time").getString(i)+": mínima "+d.getJSONArray("temperature_2m_min").getDouble(i)+" °C, máxima "+d.getJSONArray("temperature_2m_max").getDouble(i)+" °C, probabilidade máxima de precipitação "+d.getJSONArray("precipitation_probability_max").getDouble(i)+"%.";
        }else{JSONObject d=data.getJSONObject("current");text=place+" — estimativa meteorológica às "+d.getString("time")+" (hora local): "+d.getDouble("temperature_2m")+" °C; umidade "+d.getDouble("relative_humidity_2m")+"%; precipitação "+d.getDouble("precipitation")+" mm; vento "+d.getDouble("wind_speed_10m")+" km/h.";}
        return new Result("Open-Meteo",text,url+"\nhttps://open-meteo.com/","",true);
    }
    private static Result gemini(String q,SharedPreferences prefs,BooleanSupplier stop)throws Exception{
        return parseGateway(SupabaseSession.call(prefs,new JSONObject().put("mode","research").put("query",q),stop));
    }
    private static Result synthesize(String q,Result source,SharedPreferences prefs,BooleanSupplier stop){
        try{
            JSONObject j=SupabaseSession.call(prefs,new JSONObject().put("mode","synthesize").put("query",q).put("source",source.provider).put("evidence",limit(source.text,1400)),stop);
            String answer=j.optString("answer").trim(),model=j.optString("model");
            if(stop.getAsBoolean()||!enabled(prefs,"gemini"))return source;
            if(answer.isEmpty()||answer.length()>4000||!model.matches("gemini-[A-Za-z0-9.-]{1,60}"))return source;
            return new Result("Gemini + "+source.provider,"Síntese do Gemini remoto ("+model+") com base no trecho encontrado:\n"+answer,source.sources,"",true);
        }catch(Exception ignored){return source;}
    }
    static Result parseGateway(JSONObject j){
        String answer=j.optString("answer"),suggestions=j.optString("suggestions"),model=j.optString("model");JSONArray urls=j.optJSONArray("sources");
        if(answer.trim().isEmpty()||answer.length()>7000||suggestions.isEmpty()||suggestions.length()>100000||urls==null||urls.length()==0||urls.length()>20||!model.matches("gemini-[A-Za-z0-9.-]{1,60}"))return Result.fail("Gemini","Resposta do gateway sem evidência válida.");
        StringBuilder sources=new StringBuilder();
        for(int i=0;i<urls.length();i++){String url=safeUrl(urls.optString(i));if(!url.isEmpty())sources.append(url).append("\n");}
        if(sources.length()==0)return Result.fail("Gemini","Nenhuma fonte válida.");
        return new Result("Gemini + Google Search","Resposta elaborada pelo Gemini remoto ("+model+"):\n"+answer,sources.toString(),suggestions,true);
    }
    static Result parseGemini(JSONObject j){
        JSONArray ca=j.optJSONArray("candidates");JSONObject c=ca==null?null:ca.optJSONObject(0);if(c==null)return Result.fail("Gemini","Sem resposta disponível.");
        JSONObject meta=c.optJSONObject("groundingMetadata"),content=c.optJSONObject("content");
        JSONArray chunks=meta==null?null:meta.optJSONArray("groundingChunks"),supports=meta==null?null:meta.optJSONArray("groundingSupports"),parts=content==null?null:content.optJSONArray("parts");
        JSONObject entry=meta==null?null:meta.optJSONObject("searchEntryPoint");String suggestions=entry==null?"":entry.optString("renderedContent");
        if(chunks==null||supports==null||supports.length()==0||parts==null||suggestions.isEmpty()||suggestions.length()>100000)return Result.fail("Gemini","Não retornou evidência de pesquisa e sugestões verificáveis.");
        StringBuilder text=new StringBuilder(),sources=new StringBuilder();
        for(int i=0;i<parts.length();i++){JSONObject x=parts.optJSONObject(i);if(x!=null&&!x.optBoolean("thought",false))text.append(x.optString("text"));}
        Set<Integer> indices=new LinkedHashSet<>();
        for(int i=0;i<supports.length();i++){JSONObject x=supports.optJSONObject(i);JSONArray ids=x==null?null:x.optJSONArray("groundingChunkIndices");if(ids!=null)for(int k=0;k<ids.length();k++){int n=ids.optInt(k,-1);if(n>=0&&n<chunks.length())indices.add(n);}}
        for(int i:indices){JSONObject x=chunks.optJSONObject(i),w=x==null?null:x.optJSONObject("web");String url=w==null?"":safeUrl(w.optString("uri"));if(!url.isEmpty())sources.append(url).append("\n");}
        if(text.toString().trim().isEmpty()||sources.length()==0)return Result.fail("Gemini","Não retornou resposta com fontes.");
        return new Result("Gemini + Google Search","Resposta elaborada pelo Gemini remoto (não pelo GGUF):\n"+limit(text.toString(),5000),sources.toString(),suggestions,true);
    }
}
