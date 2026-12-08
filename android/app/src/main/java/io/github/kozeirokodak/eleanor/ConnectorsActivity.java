package io.github.kozeirokodak.eleanor;
import android.app.Activity;
import android.os.Bundle;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/** Separate settings screen; enabled adapters persist, network status is never assumed. */
public final class ConnectorsActivity extends Activity {
    private final ExecutorService executor=Executors.newSingleThreadExecutor();
    private final Map<String,Integer> generation=new HashMap<>();
    private final Map<String,String> status=new HashMap<>();
    private SharedPreferences prefs;private IntegrationSpec spec;
    private LinearLayout list;
    private boolean closed;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);prefs=getSharedPreferences("connectors",MODE_PRIVATE);spec=IntegrationSpec.load(this);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);int pad=dp(16);root.setPadding(pad,pad,pad,pad);
        title(root,spec.label("connectors_title","Conectores"),23);
        button(root,spec.label("connectors_back","Voltar às configurações"),v->finish());
        TextView intro=new TextView(this);intro.setText(spec.label("connectors_intro","Adicione serviços externos conforme necessário. A Eleonor continua funcionando offline. Este teste verifica somente acesso público; o login Gemini é separado."));root.addView(intro);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);scroll.addView(list);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);render();
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private void title(LinearLayout parent,String text,int size){TextView v=new TextView(this);v.setText(text);v.setTextSize(size);v.setPadding(0,dp(12),0,dp(5));parent.addView(v);}
    private Button button(LinearLayout parent,String text,View.OnClickListener action){Button b=new Button(this);b.setText(text);b.setOnClickListener(action);parent.addView(b);return b;}
    private boolean enabled(String id){return prefs.getBoolean("enabled."+id,false);}
    private int next(String id){int n=generation.getOrDefault(id,0)+1;generation.put(id,n);return n;}
    private void render(){
        list.removeAllViews();
        title(list,spec.label("active","Meus conectores"),19);
        boolean any=false;for(ConnectorCatalog.Adapter a:ConnectorCatalog.available(spec))if(enabled(a.id())){any=true;row(a,true);}
        if(!any)title(list,spec.label("empty","Nenhum conector adicionado."),14);
        title(list,spec.label("available","Disponíveis para adicionar"),19);
        boolean others=false;for(ConnectorCatalog.Adapter a:ConnectorCatalog.available(spec))if(!enabled(a.id())){others=true;row(a,false);}
        if(!others)title(list,spec.label("all_added","Todos os conectores disponíveis foram adicionados."),14);
        title(list,spec.label("future_title","Novas integrações"),19);
        title(list,spec.label("future_help","Outros conectores poderão ser disponibilizados em atualizações compatíveis."),14); UiTheme.applyTree((View)list.getParent().getParent(),UiSpec.load(this).theme);
    }
    private void row(ConnectorCatalog.Adapter a,boolean active){
        String name=spec.label(a.id()+"_name",a.name());title(list,name,18);title(list,a.target(),14);title(list,spec.label(a.id()+"_help",a.description()),14);
        if(!active){
            button(list,spec.label("add","Adicionar")+" "+name,v->{if(prefs.edit().putBoolean("enabled."+a.id(),true).commit()){status.remove(a.id());render();}else Toast.makeText(this,"Não foi possível salvar a configuração.",Toast.LENGTH_SHORT).show();});
            return;
        }
        String current=status.getOrDefault(a.id(),"Adicionado — acesso ainda não verificado.");
        title(list,current,14);
        Button test=button(list,spec.label("test","Testar conexão"),v->test(a));test.setEnabled(!"Verificando acesso…".equals(current));
        button(list,spec.label("remove","Remover")+" "+name,v->{
            if(!prefs.edit().remove("enabled."+a.id()).commit()){Toast.makeText(this,"Não foi possível remover a configuração.",Toast.LENGTH_SHORT).show();return;}
            next(a.id());status.remove(a.id());render();
        });
    }
    private void test(ConnectorCatalog.Adapter a){
        if(!enabled(a.id())||closed)return;
        int ticket=next(a.id());status.put(a.id(),"Verificando acesso…");render();
        executor.execute(()->{
            String result;try{ConnectorCatalog.ProbeResult x=a.probe(spec);result=(x.ok?"Verificado — ":"Falha — ")+x.message;}catch(Exception e){result="Falha — "+ConnectorCatalog.error(e);}
            final String message=result;
            runOnUiThread(()->{if(closed||!enabled(a.id())||generation.getOrDefault(a.id(),0)!=ticket)return;status.put(a.id(),message);render();});
        });
    }
    @Override protected void onDestroy(){closed=true;executor.shutdownNow();super.onDestroy();}
}
