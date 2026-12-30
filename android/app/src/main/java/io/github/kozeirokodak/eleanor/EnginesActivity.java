package io.github.kozeirokodak.eleanor;

import android.app.*;
import android.content.*;
import android.os.Bundle;
import android.widget.*;

import java.io.File;

/**
 * Motores de IA (missão OC-01 Rev 7, seção 6): área centralizada dos motores —
 * remotos (gateway), locais (Gemma/Qwen, gestão em LocalEnginesActivity),
 * provedores universais com chave pessoal e diagnóstico dos motores online.
 * Plugins e pesquisa permanecem exclusivos da busca; a sessão Auth0 do gateway
 * (auth de motor) é gerenciada aqui; os conectores diretos permanecem isolados
 * em Integrações.
 */
public final class EnginesActivity extends Activity {
    private SharedPreferences prefs;
    private LinearLayout page;
    private final java.util.concurrent.ExecutorService authWork=java.util.concurrent.Executors.newSingleThreadExecutor();
    private volatile boolean closed;
    private boolean authBusy;
    private String authStatus="";

    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        prefs=OnlineResearch.prefs(this);
        SupabaseSession.init(this);
        ScrollView s=new ScrollView(this);
        page=new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(16*getResources().getDisplayMetrics().density);
        page.setPadding(pad,pad,pad,pad);
        s.addView(page);
        setContentView(s);
        render();
    }

    private void label(String t,int size){TextView v=new TextView(this);v.setText(t);v.setTextSize(size);page.addView(v);}
    private void button(String t,Runnable action){Button b=new Button(this);b.setText(t);b.setOnClickListener(v->action.run());page.addView(b);}
    private void toggle(String text,String key,boolean def){CheckBox x=new CheckBox(this);x.setText(text);x.setChecked(prefs.getBoolean(key,def));page.addView(x);x.setOnCheckedChangeListener((v,on)->prefs.edit().putBoolean(key,on).apply());}

    private void render(){
        page.removeAllViews();
        label("Motores de IA",24);
        button("Voltar às configurações",this::finish);
        label("Área central dos motores. Plugins e pesquisa concentram apenas a busca; a sessão do gateway (Auth0) é gerenciada aqui; conectores diretos em Integrações.",14);

        label("Motores remotos (gateway)",19);
        toggle("Eleonor online",OnlineMode.KEY,false);
        label("OFF: conversa no aparelho, sem geração nem audição online. ON: envia apenas perguntas públicas isoladas ao motor escolhido; se falhar, usa o motor local. Chaves ficam no servidor.",14);
        button("Motor online: "+OnlineEngine.provider(prefs),this::chooseProvider);
        label("Sessão do gateway (Auth0)",19);
        label("Autentica os motores remotos e a pesquisa Gemini via Supabase. A sessão fica somente neste aparelho.",14);
        label(SupabaseSession.status(prefs),14);
        if(!SupabaseSession.auth0Session(prefs))button("Entrar com Auth0",this::gatewayLogin);
        if(SupabaseSession.present(prefs))button("Sair do Auth0 neste aparelho",this::gatewayLogout);

        label("Provedores universais (chave pessoal)",19);
        button("GERENCIADOR UNIVERSAL DE PROVEDORES",()->startActivity(new Intent(this,ProvidersManagerActivity.class)));
        button("IMPORTAR APIS .CSV (LEGADO)",()->startActivity(new Intent(this,ApiImportActivity.class)));
        label("Contas, modelos e chaves pessoais são gerenciados no gerenciador universal e no fluxo /conect dentro do chat.",14);

        label("Motores locais",19);
        button("GERENCIAR MOTORES LOCAIS (GEMMA/QWEN)",()->startActivity(new Intent(this,LocalEnginesActivity.class)));
        label(localSummary(),14);
        label("O fallback automático usa o motor local quando o online falhar.",14);

        label("Diagnóstico",19);
        button("DIAGNÓSTICO DOS MOTORES ONLINE",this::onlineDiagnostics);
        if(!authStatus.isEmpty())label(authStatus,14);
        UiTheme.applyTree(page,UiSpec.load(this).theme);
    }

    private void chooseProvider(){
        String[] labels={"Automático (OpenRouter → Gemini → Groq)","OpenRouter","Gemini","Groq","Perplexity — API pública (pode gerar custos)","GPT-OSS automático (20B → 120B grátis)","GPT-OSS 20B grátis","GPT-OSS 120B grátis","NVIDIA NIM (sua chave)"};
        new AlertDialog.Builder(this).setTitle("Motor online").setSingleChoiceItems(labels,java.util.Arrays.asList(OnlineMode.PROVIDERS).indexOf(OnlineEngine.provider(prefs)),(d,i)->{prefs.edit().putString(OnlineMode.PROVIDER,OnlineMode.PROVIDERS[i]).apply();d.dismiss();render();}).setNegativeButton("Cancelar",null).show();
    }

    private void onlineDiagnostics(){runAuth(()->{org.json.JSONObject j=SupabaseSession.call(prefs,new org.json.JSONObject().put("mode","online_status"),()->closed||!OnlineEngine.enabled(prefs));return j.optString("summary",j.toString());});}

    private String localSummary(){
        try{
            ModuleConfig cfg=new ModuleStore(this).config();
            File dir=new File(getFilesDir(),"models");
            SharedPreferences p=OnlineResearch.prefs(this);
            boolean auto=p.getBoolean("autoBrain",true);
            Models.Quant current=cfg.modelCatalog.modelOrDefault(p.getString("quant","Q4_K_M"));
            StringBuilder s=new StringBuilder(auto?"Modo: automático — a Eleonor escolhe o modelo.":"Modo: manual — "+current.label+".");
            for(Models.Quant q:cfg.modelCatalog.models()){
                File f=Models.file(dir,q);
                s.append("\n").append(q.label).append(": ").append(!f.isFile()?"não importado":NativeEngine.isResident(f.getAbsolutePath())?"residente":"standby (arquivo)");
            }
            return s.toString();
        }catch(Exception e){return "Os modelos no aparelho (Gemma/Qwen) são gerenciados em Motores locais.";}
    }

    private void gatewayLogin(){
        if(authBusy||closed)return;
        if(!OnlineEngine.enabled(prefs)){authStatus="Ative Eleonor online para conectar.";render();return;}
        if(!OnlineResearch.network(this,prefs)){authStatus=OnlineResearch.networkDenied(prefs);render();return;}
        authBusy=true;authStatus="";render();
        SupabaseSession.login(this,prefs,
            ()->runOnUiThread(()->{if(closed)return;authBusy=false;authStatus="Login Auth0 e acesso ao gateway confirmados.";render();}),
            msg->runOnUiThread(()->{if(closed)return;authBusy=false;authStatus=msg;render();}));
    }

    private void gatewayLogout(){
        if(authBusy||closed)return;
        authBusy=true;authStatus="";render();
        SupabaseSession.logout(this,prefs,
            ()->runOnUiThread(()->{if(closed)return;authBusy=false;authStatus="Sessão removida deste aparelho.";render();}),
            msg->runOnUiThread(()->{if(closed)return;authBusy=false;authStatus=msg;render();}));
    }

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