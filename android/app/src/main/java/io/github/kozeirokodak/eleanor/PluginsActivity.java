package io.github.kozeirokodak.eleanor;
import android.app.*;
import android.os.Bundle;
import android.content.*;
import android.net.Uri;
import android.text.InputType;
import android.widget.*;
public final class PluginsActivity extends Activity {
    private SharedPreferences prefs;private LinearLayout page;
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
        toggle("Priorizar Gemini em pesquisas gerais (pode gerar custos)","prefer.gemini",false);
        for(int i=0;i<OnlineResearch.IDS.length;i++){
            String id=OnlineResearch.IDS[i];label(OnlineResearch.NAMES[i],19);
            if("duckduckgo".equals(id))label("Fonte complementar, não lista de resultados de busca.",14);
            if("wikipedia".equals(id))label("Artigos públicos em português, sem chave.",14);
            if("openmeteo".equals(id)){label("Clima atual, hoje e amanhã. Sem chave para uso pessoal.",14);button("Cidade padrão: "+prefs.getString("weather.city","não definida"),()->editText("Cidade, estado","weather.city","",false));}
            if("gemini".equals(id)){
                label(prefs.contains("gemini.cipher")?"Chave armazenada no aparelho — acesso não verificado":"Chave necessária (Google AI Studio)",14);
                button("Configurar chave Gemini",this::key);
                button("Modelo: "+prefs.getString("gemini.model",OnlineResearch.MODEL),()->editText("ID do modelo Gemini","gemini.model",OnlineResearch.MODEL,true));
                button("Obter chave no Google AI Studio",()->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://aistudio.google.com/apikey")));}catch(Exception e){Toast.makeText(this,"Navegador indisponível",Toast.LENGTH_SHORT).show();}});
                button("Remover chave Gemini",()->{if(!PluginSecrets.clear(prefs))Toast.makeText(this,"Falha ao remover",Toast.LENGTH_SHORT).show();render();});
            }
            toggle("Habilitar "+OnlineResearch.NAMES[i],"enabled."+id,false);
        }
        label("Teste: habilite a pesquisa e uma fonte. Volte à conversa e diga 'Pesquise sobre fotossíntese' ou 'Qual a previsão em Porto Alegre, RS?'.",14);
    }
    private void editText(String title,String name,String fallback,boolean model){
        EditText x=new EditText(this);x.setSingleLine(true);x.setText(prefs.getString(name,fallback));
        new AlertDialog.Builder(this).setTitle(title).setView(x).setNegativeButton("Cancelar",null).setPositiveButton("Salvar",(d,w)->{String v=x.getText().toString().trim();if(v.length()>100||(model&&!v.matches("gemini-[A-Za-z0-9.-]{1,60}"))){Toast.makeText(this,"Valor inválido",Toast.LENGTH_SHORT).show();return;}prefs.edit().putString(name,v).apply();render();}).show();
    }
    private void key(){
        EditText x=new EditText(this);x.setSingleLine(true);x.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);x.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        new AlertDialog.Builder(this).setTitle("Chave Gemini").setMessage("A chave será cifrada com Android Keystore. Não será sincronizada com Supabase ou GitHub.").setView(x).setNegativeButton("Cancelar",null).setPositiveButton("Salvar",(d,w)->{try{PluginSecrets.save(prefs,x.getText().toString().trim());}catch(Exception e){Toast.makeText(this,"Não foi possível salvar a chave. Verifique o formato.",Toast.LENGTH_LONG).show();}x.setText("");render();}).show();
    }
}
