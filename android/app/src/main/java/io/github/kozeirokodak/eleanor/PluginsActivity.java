package io.github.kozeirokodak.eleanor;
import android.app.*;
import android.os.Bundle;
import android.content.*;
import android.net.Uri;
import android.text.InputType;
import android.widget.*;
public final class PluginsActivity extends Activity {
    private SharedPreferences prefs;private LinearLayout page;private IntegrationSpec spec;
    private final java.util.concurrent.ExecutorService authWork=java.util.concurrent.Executors.newSingleThreadExecutor();
    private volatile boolean closed;private boolean authBusy;private String authStatus="";
    @Override public void onCreate(Bundle b){super.onCreate(b);prefs=OnlineResearch.prefs(this);SupabaseSession.init(this);spec=IntegrationSpec.load(this);ScrollView s=new ScrollView(this);page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);int pad=(int)(16*getResources().getDisplayMetrics().density);page.setPadding(pad,pad,pad,pad);s.addView(page);setContentView(s);render();}
    private void label(String t,int size){TextView v=new TextView(this);v.setText(t);v.setTextSize(size);page.addView(v);}
    private void button(String t,Runnable action){Button b=new Button(this);b.setText(t);b.setOnClickListener(v->action.run());page.addView(b);}
    private void toggle(String text,String key,boolean def){CheckBox x=new CheckBox(this);x.setText(text);x.setChecked(prefs.getBoolean(key,def));page.addView(x);x.setOnCheckedChangeListener((v,on)->prefs.edit().putBoolean(key,on).apply());}
    private void render(){
        page.removeAllViews();label(spec.label("plugins_title","Plugins"),24);button(spec.label("plugins_back","Voltar às configurações"),this::finish);
        // Consent and cost warning stay native and cannot be hidden or changed by content.
        label("Pesquisa online é opcional. Consultas públicas serão enviadas aos provedores habilitados. Não compartilhe dados pessoais, credenciais ou conteúdo privado. O Gemini pode gerar custos.",14);
        label(spec.label("plugins_intro","Configure somente os provedores que deseja utilizar."),14);
        button("GERENCIADOR UNIVERSAL DE PROVEDORES",()->startActivity(new Intent(this,ProvidersManagerActivity.class)));
        button("IMPORTAR APIS .CSV (LEGADO)",()->startActivity(new Intent(this,ApiImportActivity.class)));
        toggle("Eleonor online",OnlineMode.KEY,false);
        label("OFF: motores locais, sem geração, pesquisa ou audição online. ON: envia apenas perguntas públicas isoladas ao motor escolhido; sem histórico, memória, áudio ou imagens. Se falhar, usa o motor local. Chaves ficam no servidor.",14);
        button("Motor online: "+OnlineEngine.provider(prefs),()->{
            String[] labels={"Automático (OpenRouter → Gemini → Groq)","OpenRouter","Gemini","Groq","Perplexity — API pública (pode gerar custos)","GPT-OSS automático (20B → 120B grátis)","GPT-OSS 20B grátis","GPT-OSS 120B grátis","NVIDIA NIM (sua chave)"};
            new AlertDialog.Builder(this).setTitle("Motor online").setSingleChoiceItems(labels,java.util.Arrays.asList(OnlineMode.PROVIDERS).indexOf(OnlineEngine.provider(prefs)),(d,i)->{prefs.edit().putString(OnlineMode.PROVIDER,OnlineMode.PROVIDERS[i]).apply();d.dismiss();render();}).setNegativeButton("Cancelar",null).show();
        });
        label("A sessão Auth0/Supabase abaixo autentica os motores online e os conectores privados via servidor: Auth0 Universal Login quando o tenant está configurado; login legado Supabase enquanto isso não é provisionado (migração não destrutiva). OpenRouter/Groq exigem habilitação e chave no servidor; Perplexity exige seleção explícita e habilitação de custos no servidor. Configurado não significa disponível.",14);
        toggle("Permitir pesquisa na internet","online",false);
        toggle("Pesquisar automaticamente quando a resposta local for insuficiente ou exigir informação atual","auto",false);
        toggle("Somente Wi-Fi","wifi",false);
        toggle("Usar Gemini para sintetizar fontes públicas habilitadas (pode gerar custos)","prefer.gemini",false);
        for(String id:spec.plugins){
            String name=OnlineResearch.pluginName(spec,id);label(name,19);
            if("duckduckgo".equals(id))label(spec.label("duckduckgo_help","Fonte complementar, não lista de resultados de busca."),14);
            if("wikipedia".equals(id))label(spec.label("wikipedia_help","Artigos públicos em português, sem chave."),14);
            if("openmeteo".equals(id)){label(spec.label("openmeteo_help","Clima atual, hoje e amanhã. Sem chave para uso pessoal."),14);button(spec.label("city","Cidade padrão")+": "+prefs.getString("weather.city","não definida"),()->editText("Cidade, estado","weather.city","",false));}
            if("gemini".equals(id)){
                label(spec.label("gemini_help","Chave no Supabase. Seleção automática de modelos; Google Search conforme plano."),14);
                if(spec.weatherTool){toggle("Permitir ferramenta de clima do Gemini (Open-Meteo; envia apenas a cidade pública)","gemini.weather_tool",true);label("Não precisa ativar o plugin Open-Meteo separado. O Gemini interpreta dados da previsão quando disponível; a fonte original permanece visível.",14);}
                if(spec.generalEnabled){toggle("Priorizar Gemini para perguntas gerais (envia a pergunta pública ao Gemini)","gemini.first",false);label("Sem prioridade, a geração auxilia quando o modelo local não consegue responder. Use Gemini: seguido de uma pergunta geral para testar diretamente.",14);}
                label(SupabaseSession.status(prefs),14);
                if(!authStatus.isEmpty())label(authStatus,14);
                if(!authBusy){button(SupabaseSession.auth0Configured(this)?"Entrar com Auth0":"Entrar no Supabase",this::login);
                    if(SupabaseSession.present(prefs)){
                        for(IntegrationSpec.Diagnostic action:spec.diagnostics)button(action.label,()->diagnostic(action.id));
                        button(SupabaseSession.auth0Session(prefs)?"Sair do Auth0 neste aparelho":"Sair do Supabase neste aparelho",this::logout);
                    }}
                else label("Verificando...",14);
            }
            toggle("Habilitar "+name,"enabled."+id,false);
        }
        button("DIAGNÓSTICO DOS MOTORES ONLINE",this::onlineDiagnostics);
        label(spec.label("diagnostic_help","Testes Gemini independentes: geração de texto não exige outros plugins. Pesquisa Google exige acesso ao recurso."),14); UiTheme.applyTree(page,UiSpec.load(this).theme);
    }
    private void editText(String title,String name,String fallback,boolean model){
        EditText x=new EditText(this);x.setSingleLine(true);x.setText(prefs.getString(name,fallback));
        new AlertDialog.Builder(this).setTitle(title).setView(x).setNegativeButton("Cancelar",null).setPositiveButton("Salvar",(d,w)->{String v=x.getText().toString().trim();if(v.length()>100||(model&&!v.matches("gemini-[A-Za-z0-9.-]{1,60}"))){Toast.makeText(this,"Valor inválido",Toast.LENGTH_SHORT).show();return;}prefs.edit().putString(name,v).apply();render();}).show();
    }
    private void login(){
        if(authBusy||closed)return;
        if(SupabaseSession.auth0Configured(this)){
            if(!OnlineEngine.enabled(prefs)){authStatus="Ative Eleonor online para conectar.";render();return;}
            if(!OnlineResearch.network(this,prefs)){authStatus=OnlineResearch.networkDenied(prefs);render();return;}
            authBusy=true;authStatus="";render();
            SupabaseSession.login(this,prefs,
                ()->runOnUiThread(()->{
                    if(closed)return;
                    authBusy=false;
                    runAuth(()->{SupabaseSession.call(prefs,new org.json.JSONObject().put("mode","online_status"),()->closed||!OnlineEngine.enabled(prefs));return "Login Auth0 e acesso ao gateway confirmados.";});
                }),
                msg->runOnUiThread(()->{if(closed)return;authBusy=false;authStatus=msg;render();}));
            return;
        }
        // Login legado Supabase (e-mail/senha) — fallback não destrutivo enquanto o tenant Auth0 não está provisionado.
        LinearLayout fields=new LinearLayout(this);fields.setOrientation(LinearLayout.VERTICAL);
        EditText email=new EditText(this);email.setHint("E-mail do usuário Eleonor");email.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);email.setSingleLine(true);fields.addView(email);
        EditText password=new EditText(this);password.setHint("Senha");password.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);password.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);password.setSingleLine(true);fields.addView(password);
        new AlertDialog.Builder(this).setTitle("Entrar no Supabase Eleonor").setMessage("Use o usuário autorizado do projeto. Não é a senha da sua conta administrativa Supabase.").setView(fields).setNegativeButton("Cancelar",null).setPositiveButton("Entrar",(d,w)->{
            final String e=email.getText().toString().trim(),pw=password.getText().toString();password.setText("");
            if(e.isEmpty()||pw.isEmpty()||e.length()>320||pw.length()>1024){authStatus="Informe e-mail e senha.";render();return;}
            runAuth(()->{SupabaseSession.login(prefs,e,pw,()->closed);SupabaseSession.call(prefs,new org.json.JSONObject().put("mode","online_status"),()->closed||!OnlineEngine.enabled(prefs));return "Acesso ao serviço online confirmado.";});
        }).show();
    }
    private void logout(){
        if(authBusy||closed)return;
        authBusy=true;authStatus="";render();
        SupabaseSession.logout(this,prefs,
            ()->runOnUiThread(()->{if(closed)return;authBusy=false;authStatus="Sessão removida deste aparelho.";render();}),
            msg->runOnUiThread(()->{if(closed)return;authBusy=false;authStatus=msg;render();}));
    }
    private void diagnostic(String id){
        if(!OnlineResearch.allowed(prefs)||!OnlineResearch.enabled(prefs,"gemini")){
            authStatus="Habilite pesquisa online e Gemini para este teste.";render();return;
        }
        // The signed descriptor identifies a server-registered diagnostic; no arbitrary URL, payload or action.
        runAuth(()->{
            long start=android.os.SystemClock.elapsedRealtime();
            org.json.JSONObject j=SupabaseSession.call(prefs,new org.json.JSONObject().put("mode","diagnostic").put("id",id),()->closed||!OnlineResearch.allowed(prefs)||!OnlineResearch.enabled(prefs,"gemini"));
            String timing=OnlineResearch.formatTiming(j);
            return DiagnosticResult.format(j)+"\nTempo no aparelho: "+(android.os.SystemClock.elapsedRealtime()-start)+" ms"+(timing.isEmpty()?"":"\n"+timing);
        });
    }
    private void onlineDiagnostics(){runAuth(()->{org.json.JSONObject j=SupabaseSession.call(prefs,new org.json.JSONObject().put("mode","online_status"),()->closed||!OnlineEngine.enabled(prefs));return j.optString("summary",j.toString());});}
    private interface AuthAction{String run()throws Exception;}
    private void runAuth(AuthAction action){
        if(authBusy||closed)return;
        if(!OnlineEngine.enabled(prefs)){authStatus="Ative Eleonor online para conectar.";render();return;}
        if(!OnlineResearch.network(this,prefs)){authStatus=OnlineResearch.networkDenied(prefs);render();return;}
        authBusy=true;authStatus="";render();
        authWork.execute(()->{String s;try{s=action.run();}catch(Exception e){s=SupabaseSession.describe(e);}final String result=s;runOnUiThread(()->{if(closed)return;authBusy=false;authStatus=result;render();});});
    }
    @Override protected void onDestroy(){closed=true;authWork.shutdownNow();super.onDestroy();}
}
