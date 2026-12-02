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
    private SharedPreferences prefs;
    private LinearLayout list;
    private boolean closed;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);prefs=getSharedPreferences("connectors",MODE_PRIVATE);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);int pad=dp(16);root.setPadding(pad,pad,pad,pad);
        title(root,"Conectores",23);
        button(root,"Voltar às configurações",v->finish());
        TextView intro=new TextView(this);intro.setText("Adicione serviços externos conforme necessário. A Eleonor continua funcionando offline. Nenhuma sessão de conta é criada nesta versão.");root.addView(intro);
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
        title(list,"Meus conectores",19);
        boolean any=false;for(ConnectorCatalog.Adapter a:ConnectorCatalog.available())if(enabled(a.id())){any=true;row(a,true);}
        if(!any)title(list,"Nenhum conector adicionado.",14);
        title(list,"Disponíveis para adicionar",19);
        boolean others=false;for(ConnectorCatalog.Adapter a:ConnectorCatalog.available())if(!enabled(a.id())){others=true;row(a,false);}
        if(!others)title(list,"Todos os conectores disponíveis foram adicionados.",14);
        title(list,"Novas integrações",19);
        title(list,"Outros conectores poderão ser disponibilizados em atualizações compatíveis.",14);
    }
    private void row(ConnectorCatalog.Adapter a,boolean active){
        title(list,a.name(),18);title(list,a.target(),14);title(list,a.description(),14);
        if(!active){
            button(list,"Adicionar "+a.name(),v->{if(prefs.edit().putBoolean("enabled."+a.id(),true).commit()){status.remove(a.id());render();}else Toast.makeText(this,"Não foi possível salvar a configuração.",Toast.LENGTH_SHORT).show();});
            return;
        }
        String current=status.getOrDefault(a.id(),"Adicionado — acesso ainda não verificado.");
        title(list,current,14);
        Button test=button(list,"Testar conexão",v->test(a));test.setEnabled(!"Verificando acesso…".equals(current));
        button(list,"Remover "+a.name(),v->{
            if(!prefs.edit().remove("enabled."+a.id()).commit()){Toast.makeText(this,"Não foi possível remover a configuração.",Toast.LENGTH_SHORT).show();return;}
            next(a.id());status.remove(a.id());render();
        });
    }
    private void test(ConnectorCatalog.Adapter a){
        if(!enabled(a.id())||closed)return;
        int ticket=next(a.id());status.put(a.id(),"Verificando acesso…");render();
        executor.execute(()->{
            String result;try{ConnectorCatalog.ProbeResult x=a.probe();result=(x.ok?"Verificado — ":"Falha — ")+x.message;}catch(Exception e){result="Falha — "+ConnectorCatalog.error(e);}
            final String message=result;
            runOnUiThread(()->{if(closed||!enabled(a.id())||generation.getOrDefault(a.id(),0)!=ticket)return;status.put(a.id(),message);render();});
        });
    }
    @Override protected void onDestroy(){closed=true;executor.shutdownNow();super.onDestroy();}
}
