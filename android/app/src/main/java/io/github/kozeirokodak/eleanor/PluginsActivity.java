package io.github.kozeirokodak.eleanor;
import android.app.*;
import android.os.Bundle;
import android.content.*;
import android.net.Uri;
import android.text.InputType;
import android.widget.*;
public final class PluginsActivity extends Activity {
    private SharedPreferences prefs;private LinearLayout page;
    private final java.util.concurrent.ExecutorService authWork=java.util.concurrent.Executors.newSingleThreadExecutor();
    private volatile boolean closed;private boolean authBusy;private String authStatus="";
    @Override public void onCreate(Bundle b){super.onCreate(b);prefs=OnlineResearch.prefs(this);ScrollView s=new ScrollView(this);page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);int pad=(int)(16*getResources().getDisplayMetrics().density);page.setPadding(pad,pad,pad,pad);s.addView(page);setContentView(s);render();}
    private void label(String t,int size){TextView v=new TextView(this);v.setText(t);v.setTextSize(size);page.addView(v);}
    private void button(String t,Runnable action){Button b=new Button(this);b.setText(t);b.setOnClickListener(v->action.run());page.addView(b);}
    private void toggle(String text,String key,boolean def){CheckBox x=new CheckBox(this);x.setText(text);x.setChecked(prefs.getBoolean(key,def));page.addView(x);x.setOnCheckedChangeListener((v,on)->prefs.edit().putBoolean(key,on).apply());}
    private void render(){
        page.removeAllViews();label("Plugins",24);button("Voltar às configurações",this::finish);
        label("Pesquisa online é opcional. Consultas públicas serão enviadas aos provedores habilitados. Não compartilhe dados pessoais, credenciais ou conteúdo privado. O Gemini pode gerar custos.",14);
        toggle("Permitir pesquisa na internet","online",false);
        toggle("Pesquisar automaticamente quando a resposta local for insuficiente ou exigir informação atual","auto",false);
        toggle("Somente Wi-Fi","wifi",true);
        toggle("Usar Gemini para sintetizar fontes públicas habilitadas (pode gerar custos)","prefer.gemini",false);
        for(int i=0;i<OnlineResearch.IDS.length;i++){
            String id=OnlineResearch.IDS[i];label(OnlineResearch.NAMES[i],19);
            if("duckduckgo".equals(id))label("Fonte complementar, não lista de resultados de busca.",14);
            if("wikipedia".equals(id))label("Artigos públicos em português, sem chave.",14);
            if("openmeteo".equals(id)){label("Clima atual, hoje e amanhã. Sem chave para uso pessoal.",14);button("Cidade padrão: "+prefs.getString("weather.city","não definida"),()->editText("Cidade, estado","weather.city","",false));}
            if("gemini".equals(id)){
                label("Chave no Supabase. Seleção automática de modelos; Google Search conforme plano.",14);
                label(SupabaseSession.present(prefs)?"Sessão local armazenada — autorização ainda precisa ser verificada":"Entre com seu usuário autorizado do Supabase Eleonor.",14);
                if(!authStatus.isEmpty())label(authStatus,14);
                if(!authBusy){button("Entrar no Supabase",this::login);
                    if(SupabaseSession.present(prefs)){button("Testar geração Gemini (sem pesquisa)",this::testGeneration);button("Verificar catálogo Gemini",this::probe);button("Testar pesquisa Google",this::testSearch);button("Sair do Supabase neste aparelho",()->{if(SupabaseSession.logout(prefs)){authStatus="Sessão local removida.";}else authStatus="Falha ao remover sessão.";render();});}}
                else label("Verificando...",14);
            }
            toggle("Habilitar "+OnlineResearch.NAMES[i],"enabled."+id,false);
        }
        label("Testes Gemini independentes: geração de texto não exige outros plugins. Pesquisa Google exige um modelo com acesso ao recurso.",14);
    }
    private void editText(String title,String name,String fallback,boolean model){
        EditText x=new EditText(this);x.setSingleLine(true);x.setText(prefs.getString(name,fallback));
        new AlertDialog.Builder(this).setTitle(title).setView(x).setNegativeButton("Cancelar",null).setPositiveButton("Salvar",(d,w)->{String v=x.getText().toString().trim();if(v.length()>100||(model&&!v.matches("gemini-[A-Za-z0-9.-]{1,60}"))){Toast.makeText(this,"Valor inválido",Toast.LENGTH_SHORT).show();return;}prefs.edit().putString(name,v).apply();render();}).show();
    }
    private void login(){
        LinearLayout fields=new LinearLayout(this);fields.setOrientation(LinearLayout.VERTICAL);
        EditText email=new EditText(this);email.setHint("E-mail do usuário Eleonor");email.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);email.setSingleLine(true);fields.addView(email);
        EditText password=new EditText(this);password.setHint("Senha");password.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);password.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);password.setSingleLine(true);fields.addView(password);
        new AlertDialog.Builder(this).setTitle("Entrar no Supabase Eleonor").setMessage("Use o usuário autorizado do projeto. Não é a senha da sua conta administrativa Supabase.").setView(fields).setNegativeButton("Cancelar",null).setPositiveButton("Entrar",(d,w)->{
            final String e=email.getText().toString().trim(),pw=password.getText().toString();password.setText("");
            if(e.isEmpty()||pw.isEmpty()||e.length()>320||pw.length()>1024){authStatus="Informe e-mail e senha.";render();return;}
            runAuth(()->{SupabaseSession.login(prefs,e,pw,()->closed);return "Sessão salva; teste o Gemini para verificar a autorização.";});
        }).show();
    }
    private void probe(){runAuth(()->{org.json.JSONObject j=SupabaseSession.call(prefs,new org.json.JSONObject().put("mode","probe"),()->closed);return j.optBoolean("ok")?"Chave e modelo verificados: "+j.optString("model")+" (pesquisa ainda não testada).":"Verificação não confirmada.";});}
    private boolean geminiTestAllowed(){
        if(!OnlineResearch.allowed(prefs)||!OnlineResearch.enabled(prefs,"gemini")){
            authStatus="Habilite somente pesquisa online e Gemini para este teste.";render();return false;
        }
        return true;
    }
    private void testGeneration(){
        if(!geminiTestAllowed())return;
        runAuth(()->{
            org.json.JSONObject j=SupabaseSession.call(prefs,new org.json.JSONObject().put("mode","test_generation"),()->closed);
            String model=j.optString("model"),answer=j.optString("answer");
            if(!model.matches("gemini-[A-Za-z0-9.-]{1,60}")||answer.isEmpty())return "Teste inconclusivo: resposta inválida.";
            String attempts=SupabaseSession.attemptSummary(j);
            return (j.optBoolean("ok")&&"ELEANOR_OK".equals(answer.trim())?"Geração real aprovada":"Geração retornou resposta diferente do esperado")
                +"\nModelo: "+model+"\nResposta: "+answer.substring(0,Math.min(200,answer.length()))+attempts+"\nSem Google Search ou outros plugins.";
        });
    }
    private void testSearch(){
        if(!geminiTestAllowed())return;
        runAuth(()->{
            org.json.JSONObject j=SupabaseSession.call(prefs,new org.json.JSONObject().put("mode","research").put("query","Localize a página oficial da NASA e explique o objetivo da agência."),()->closed);
            OnlineResearch.Result result=OnlineResearch.parseGateway(j);
            return result.ok?"Google Search aprovado: "+j.optString("model")+"\n"+result.display():"Google Search inconclusivo: "+result.text;
        });
    }
    private interface AuthAction{String run()throws Exception;}
    private void runAuth(AuthAction action){
        if(authBusy||closed)return;
        if(!OnlineResearch.network(this,prefs)){authStatus="Internet indisponível ou fora do Wi-Fi autorizado.";render();return;}
        authBusy=true;authStatus="";render();
        authWork.execute(()->{String s;try{s=action.run();}catch(Exception e){s=SupabaseSession.describe(e);}final String result=s;runOnUiThread(()->{if(closed)return;authBusy=false;authStatus=result;render();});});
    }
    @Override protected void onDestroy(){closed=true;authWork.shutdownNow();super.onDestroy();}
}
