package io.github.kozeirokodak.eleanor;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.*;

import java.io.File;
import java.io.InputStream;

/**
 * Motores de audição (Vosk/Whisper/Google-Android) — missão OC-01 Rev 7, seção 6
 * (incremento 3): concentração da gestão dos modelos de audição — seleção do motor,
 * importação de Whisper e importação da voz offline (Vosk PT ZIP). Lançada de
 * Configurações > Voz e audição. O estado é persistido na MESMA preferência
 * ("speechChoice") consumida por MainActivity e pelos controles do robô; a troca
 * durante sessão ativa permanece nos controles do robô (contexto de execução).
 * Modelos de sistema (Google/Android) não exigem importação.
 */
public final class VoiceEnginesActivity extends Activity {
    private static final int IMPORT_VOICE=1, IMPORT_SPEECH=2;
    private ModuleStore modules;
    private boolean busy;
    private String pendingSpeechId="", pendingSpeechSha="";
    private String notice="";
    private LinearLayout page;
    private final java.util.concurrent.ExecutorService work=java.util.concurrent.Executors.newSingleThreadExecutor();
    private volatile boolean closed;

    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        try{modules=new ModuleStore(this);}catch(Exception e){modules=null;android.util.Log.w("EleanorVoice","Conteúdo indisponível; usando catálogo padrão",e);}
        if(b!=null){pendingSpeechId=b.getString("pendingSpeechId","");pendingSpeechSha=b.getString("pendingSpeechSha","");}
        page=new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(16*getResources().getDisplayMetrics().density);
        page.setPadding(pad,pad,pad,pad);
        ScrollView s=new ScrollView(this);
        s.addView(page);
        setContentView(s);
        render();
    }

    private ModuleConfig config(){return modules==null?ModuleConfig.defaults():modules.config();}
    private SpeechModels.Choice current(){return config().modelCatalog.speechOrDefault(getPreferences(0).getString("speechChoice","VOSK"));}

    private void label(String t,int size){TextView v=new TextView(this);v.setText(t);v.setTextSize(size);page.addView(v);}
    private void button(String t,View.OnClickListener l){Button b=new Button(this);b.setText(t);b.setOnClickListener(l);page.addView(b);}

    private String statusOf(SpeechModels.Choice c){
        if(c.system())return "serviço do sistema (não requer importação)";
        return SpeechModels.ready(getFilesDir(),c)?"importado":"não importado";
    }

    private void render(){
        page.removeAllViews();
        label("Motores de audição",24);
        button("Voltar",v->finish());
        label("Motor de escuta da Eleonor. A seleção é usada no modo offline estrito; o modo com rede exige autorização por sessão. Modelos de sistema (Google/Android) não requerem importação.",14);
        SpeechModels.Choice cur=current();
        label("Motor atual: "+cur.label+" — "+statusOf(cur),14);
        button("Selecionar motor de audição",v->chooseSpeech());
        label("Importar",19);
        button("Importar Whisper",v->importSpeech());
        button("Importar voz offline (Vosk PT ZIP)",v->importVoice());
        label(catalogLine(),14);
        if(!notice.isEmpty())label(notice,14);
        UiTheme.applyTree(page,UiSpec.load(this).theme);
    }

    private String catalogLine(){
        StringBuilder s=new StringBuilder("Catálogo:");
        for(SpeechModels.Choice c:config().modelCatalog.speech())s.append("\n").append(c.label).append(": ").append(statusOf(c));
        return s.toString();
    }

    private void chooseSpeech(){
        if(busy||closed)return;
        SpeechModels.Choice[] choices=config().modelCatalog.speech();
        String[] labels=new String[choices.length];
        for(int i=0;i<choices.length;i++)labels[i]=choices[i].label+" — "+statusOf(choices[i]);
        SpeechModels.Choice cur=current();
        new AlertDialog.Builder(this).setTitle("Motor de audição").setSingleChoiceItems(labels,ModelCatalog.index(choices,cur),(d,w)->{
            if(busy||closed){d.dismiss();return;}
            SpeechModels.Choice pick=config().modelCatalog.findSpeech(choices[w].id);
            if(pick!=null&&pick.sha.equals(choices[w].sha))getPreferences(0).edit().putString("speechChoice",pick.name()).apply();
            d.dismiss();render();
        }).setNegativeButton("Cancelar",null).show();
    }

    private void importSpeech(){
        if(busy||closed)return;
        SpeechModels.Choice[] list=java.util.Arrays.stream(config().modelCatalog.speech()).filter(SpeechModels.Choice::whisper).toArray(SpeechModels.Choice[]::new);
        String[] names=new String[list.length];
        for(int i=0;i<list.length;i++)names[i]=list[i].label;
        new AlertDialog.Builder(this).setTitle("Importar modelo Whisper").setItems(names,(dialog,which)->{
            SpeechModels.Choice c=config().modelCatalog.findSpeech(list[which].id);
            if(c==null||!c.whisper()||!c.sha.equals(list[which].sha)||busy||closed)return;
            pendingSpeechId=c.id;pendingSpeechSha=c.sha;
            openDocument(IMPORT_SPEECH);
        }).setNegativeButton("Cancelar",null).show();
    }

    private void importVoice(){
        if(busy||closed)return;
        openDocument(IMPORT_VOICE);
    }

    private void openDocument(int code){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(i,code);
    }

    @Override protected void onActivityResult(int request,int code,Intent data){
        super.onActivityResult(request,code,data);
        if(code!=RESULT_OK||data==null||data.getData()==null||busy||closed)return;
        if(request!=IMPORT_VOICE&&request!=IMPORT_SPEECH)return;
        final Uri uri=data.getData();
        final SpeechModels.Choice choice=request==IMPORT_SPEECH?config().modelCatalog.findSpeech(pendingSpeechId):null;
        if(request==IMPORT_SPEECH&&(choice==null||!choice.sha.equals(pendingSpeechSha))){notice="Catálogo mudou; escolha o modelo novamente.";render();return;}
        pendingSpeechId="";pendingSpeechSha="";
        busy=true;notice="Importando...";render();
        work.execute(()->{
            String message;
            try(InputStream in=getContentResolver().openInputStream(uri)){
                if(in==null)throw new java.io.IOException("Arquivo indisponível");
                if(request==IMPORT_SPEECH){SpeechModels.install(in,getFilesDir(),choice);message="Modelo validado: "+choice.label;}
                else{VoiceModel.install(in,getFilesDir());message="Modelo de voz importado.";}
            }catch(Exception|LinkageError e){message="Falha na importação: "+e.getMessage();}
            final String msg=message;
            runOnUiThread(()->{if(closed)return;busy=false;notice=msg;render();});
        });
    }

    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        state.putString("pendingSpeechId",pendingSpeechId);
        state.putString("pendingSpeechSha",pendingSpeechSha);
    }

    @Override protected void onDestroy(){closed=true;work.shutdownNow();super.onDestroy();}
}