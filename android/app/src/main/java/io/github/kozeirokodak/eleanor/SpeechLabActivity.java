package io.github.kozeirokodak.eleanor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

/** Human-referenced, local-only ASR comparison lab. */
public final class SpeechLabActivity extends Activity {
    private static final int PERM_MIC=71;
    private static final String[] LANGUAGES={"pt-BR","en-US","es-ES"};
    private static final String[][] PHRASES={
        {"Eleonor está me ouvindo com clareza","Hoje eu preciso organizar três tarefas importantes","O caminhão chegou cedo ao depósito"},
        {"Eleanor can you hear me clearly","Today I need to organize three important tasks","The truck arrived early at the warehouse"},
        {"Eleonor puedes escucharme con claridad","Hoy necesito organizar tres tareas importantes","El camión llegó temprano al depósito"}
    };
    private ModuleConfig config;private LocalVoice voice;private SpeechModels.Choice[] engines;
    private Spinner engine,language;private EditText reference;private TextView status,result,history;private Button start,finish;
    private boolean busy,networkApproved;private int phraseIndex;private long started;

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        try{config=new ModuleStore(this).config();}catch(Exception e){config=ModuleConfig.defaults();}
        engines=config.modelCatalog.speech();
        LinearLayout page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);int pad=Math.round(16*getResources().getDisplayMetrics().density);page.setPadding(pad,pad,pad,pad);
        text(page,"Laboratório de fala",23);
        text(page,"Compara a transcrição com uma frase de referência e calcula WER/CER. Salva somente textos e métricas neste aparelho; nunca salva áudio. Os resultados medem este ambiente e não treinam pesos automaticamente.",14);
        button(page,"Voltar",v->finish());
        text(page,"Motor",18);engine=new Spinner(this);String[] labels=new String[engines.length];for(int i=0;i<engines.length;i++)labels[i]=engines[i].label;engine.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,labels));page.addView(engine);
        SpeechModels.Choice selected=config.modelCatalog.speechOrDefault(getIntent().getStringExtra("speechChoice"));engine.setSelection(ModelCatalog.index(engines,selected));
        text(page,"Idioma da frase",18);language=new Spinner(this);language.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Português","English","Español"}));page.addView(language);
        language.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> p){}public void onItemSelected(android.widget.AdapterView<?> p,View v,int pos,long id){phraseIndex=0;loadPhrase();}});
        reference=new EditText(this);reference.setHint("Frase de referência");reference.setMinLines(2);page.addView(reference);
        button(page,"Próxima frase",v->{phraseIndex=(phraseIndex+1)%PHRASES[language.getSelectedItemPosition()].length;loadPhrase();});
        start=button(page,"Iniciar teste",v->begin());finish=button(page,"Concluir fala",v->{if(voice!=null&&voice.canFinish()){voice.finish();finish.setEnabled(false);}});finish.setEnabled(false);
        button(page,"Cancelar teste",v->cancel());
        status=text(page,"Pronto para medir.",15);result=text(page,"",14);result.setTextIsSelectable(true);
        text(page,"Histórico comparativo",18);history=text(page,"",13);history.setTextIsSelectable(true);
        button(page,"Apagar histórico local",v->new AlertDialog.Builder(this).setTitle("Apagar métricas?").setMessage("Remove somente textos e métricas do Laboratório de fala neste aparelho.").setPositiveButton("Apagar",(d,w)->{SpeechLabStore.clear(this);renderHistory();}).setNegativeButton("Cancelar",null).show());
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.addView(page);setContentView(scroll);loadPhrase();renderHistory();
    }

    private TextView text(LinearLayout parent,String value,int size){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setPadding(0,8,0,8);parent.addView(t);return t;}
    private Button button(LinearLayout parent,String label,View.OnClickListener listener){Button b=new Button(this);b.setText(label);b.setOnClickListener(listener);parent.addView(b);return b;}
    private void loadPhrase(){if(reference!=null)reference.setText(PHRASES[language.getSelectedItemPosition()][phraseIndex]);}
    private SpeechModels.Choice choice(){int i=Math.max(0,Math.min(engines.length-1,engine.getSelectedItemPosition()));return engines[i];}
    private void begin(){
        if(busy)return;String expected=reference.getText().toString().trim();if(expected.isEmpty()){status.setText("Digite uma frase de referência.");return;}
        SpeechModels.Choice selected=choice();
        if(selected.network()&&!networkApproved){new AlertDialog.Builder(this).setTitle("Permitir reconhecimento com internet?").setMessage("O serviço Android pode enviar o áudio deste teste para processamento externo e consumir dados móveis. A autorização vale somente nesta tela.").setPositiveButton("Permitir",(d,w)->{networkApproved=true;begin();}).setNegativeButton("Cancelar",null).show();return;}
        if(!SpeechModels.ready(getFilesDir(),selected)){status.setText("Importe "+selected.label+" nas Configurações.");return;}
        if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},PERM_MIC);return;}
        ensureVoice();busy=true;started=SystemClock.elapsedRealtime();start.setEnabled(false);finish.setEnabled(false);engine.setEnabled(false);language.setEnabled(false);status.setText("Preparando "+selected.label+"...");result.setText("");
        String tag=LANGUAGES[language.getSelectedItemPosition()];voice.setLanguages(tag,tag,tag);voice.listen(selected);
    }

    private void ensureVoice(){
        if(voice!=null)return;
        voice=new LocalVoice(this,config,"economy",new LocalVoice.Listener(){
            public void state(String state,String detail){status.setText(detail);finish.setEnabled(voice!=null&&voice.canFinish());if("idle".equals(state)&&busy){busy=false;unlock();}}
            public void partial(String text){status.setText("Ouvindo: "+text);finish.setEnabled(voice!=null&&voice.canFinish());}
            public void heard(VoiceTranscript transcript,String diagnostics){complete(transcript,diagnostics);}
            public void spoken(){}public void interrupted(){}public void audioNotice(String detail){status.setText(detail);}
        });
        voice.setFilters(getIntent().getBooleanExtra("audioFilters",true));voice.setBargeIn(false);voice.setRecordingCompatibility(getIntent().getBooleanExtra("recordingCompatibility",false));
    }

    private void complete(VoiceTranscript transcript,String diagnostics){
        long elapsed=Math.max(0,SystemClock.elapsedRealtime()-started);String expected=reference.getText().toString().trim();SpeechMetrics.Result metric=SpeechMetrics.compare(expected,transcript.text);
        boolean saved=SpeechLabStore.add(this,choice(),LANGUAGES[language.getSelectedItemPosition()],expected,transcript.text,metric,elapsed,diagnostics);
        result.setText("Esperado: "+expected+"\nOuvido: "+transcript.text+"\n"+metric.label()+"\nTempo total "+elapsed+" ms\n"+diagnostics);
        status.setText(saved?"Teste concluído. Repita a mesma frase no mesmo ambiente para comparar motores.":"Teste concluído, mas o histórico local não pôde ser salvo.");busy=false;unlock();renderHistory();
    }
    private void unlock(){start.setEnabled(true);finish.setEnabled(false);engine.setEnabled(true);language.setEnabled(true);}
    private void cancel(){if(voice!=null)voice.stop();busy=false;unlock();status.setText("Teste cancelado; nenhum resultado foi salvo.");}
    private void renderHistory(){if(history!=null)history.setText(SpeechLabStore.report(this));}
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){super.onRequestPermissionsResult(request,permissions,grants);if(request==PERM_MIC){if(grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED)begin();else status.setText("Permissão de microfone necessária.");}}
    @Override protected void onStop(){
        if(voice!=null){voice.close();voice=null;}
        if(busy&&status!=null)status.setText("Teste interrompido ao sair da tela; nenhum resultado foi salvo.");
        busy=false;networkApproved=false;if(start!=null)unlock();super.onStop();
    }
}
