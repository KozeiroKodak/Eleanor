package io.github.kozeirokodak.eleanor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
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
    private Spinner engine,language;private EditText reference;private TextView status,result,history;private Button start,finish,next,clear;private Spinner environment;
    private boolean busy,networkApproved,saving;private int phraseIndex;private SpeechLabTrial trial;
    private final Handler handler=new Handler(Looper.getMainLooper());private Runnable deadline;
    private static final ExecutorService STORAGE=Executors.newSingleThreadExecutor();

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
        text(page,"Ambiente",18);environment=new Spinner(this);environment.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Silencioso","Ruído moderado","Ruído intenso","Gravação de tela","Não informado"}));page.addView(environment);
        reference=new EditText(this);reference.setHint("Frase de referência");reference.setMinLines(2);page.addView(reference);
        next=button(page,"Próxima frase",v->{if(busy||saving)return;phraseIndex=(phraseIndex+1)%PHRASES[language.getSelectedItemPosition()].length;loadPhrase();});
        start=button(page,"Iniciar teste",v->begin());finish=button(page,"Concluir fala",v->{if(voice!=null&&voice.canFinish()){voice.finish();finish.setEnabled(false);}});finish.setEnabled(false);
        button(page,"Cancelar teste",v->cancel());
        status=text(page,"Pronto para medir.",15);result=text(page,"",14);result.setTextIsSelectable(true);
        text(page,"Histórico comparativo",18);history=text(page,"",13);history.setTextIsSelectable(true);
        UiTheme.applyTree(page,UiSpec.load(this).theme);\n        clear=button(page,"Apagar histórico local",v->new AlertDialog.Builder(this).setTitle("Apagar métricas?").setMessage("Remove somente textos e métricas do Laboratório de fala neste aparelho.").setPositiveButton("Apagar",(d,w)->clearHistory()).setNegativeButton("Cancelar",null).show());
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.addView(page);setContentView(scroll);loadPhrase();renderHistory();
    }

    private TextView text(LinearLayout parent,String value,int size){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setPadding(0,8,0,8);parent.addView(t);return t;}
    private Button button(LinearLayout parent,String label,View.OnClickListener listener){Button b=new Button(this);b.setText(label);b.setOnClickListener(listener);parent.addView(b);return b;}
    private void loadPhrase(){if(reference!=null)reference.setText(PHRASES[language.getSelectedItemPosition()][phraseIndex]);}
    private SpeechModels.Choice choice(){int i=Math.max(0,Math.min(engines.length-1,engine.getSelectedItemPosition()));return engines[i];}
    private void begin(){
        if(busy||saving)return;String expected=reference.getText().toString().trim();if(SpeechMetrics.normalize(expected).isEmpty()||expected.length()>500){status.setText("Digite uma frase de referência válida de até 500 caracteres.");return;}
        SpeechModels.Choice selected=choice();
        if(selected.network()&&!networkApproved){new AlertDialog.Builder(this).setTitle("Permitir reconhecimento com internet?").setMessage("O serviço Android pode enviar o áudio deste teste para processamento externo e consumir dados móveis. A autorização vale somente nesta tela.").setPositiveButton("Permitir",(d,w)->{networkApproved=true;begin();}).setNegativeButton("Cancelar",null).show();return;}
        if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},PERM_MIC);return;}
        String tag=LANGUAGES[language.getSelectedItemPosition()];
        String profile=android.os.Build.MODEL+" / core "+installedCore()+" r"+config.revision+" / economy / filtros "+getIntent().getBooleanExtra("audioFilters",true)+" / gravação "+getIntent().getBooleanExtra("recordingCompatibility",false);
        trial=new SpeechLabTrial(expected,selected.id,selected.label,selected.sha.isEmpty()?"serviço/modelo instalado":selected.sha,tag,String.valueOf(environment.getSelectedItem()),profile,SystemClock.elapsedRealtime(),System.currentTimeMillis());
        busy=true;lock();status.setText("Preparando "+selected.label+"...");result.setText("");
        if(!SpeechModels.ready(getFilesDir(),selected)){terminal(SpeechLabTrial.Outcome.UNAVAILABLE,null,"Importe "+selected.label+" nas Configurações.");return;}
        SpeechLabTrial current=trial;
        deadline=()->{if(trial==current&&current.pending()){terminal(SpeechLabTrial.Outcome.TIMEOUT,null,"Tempo limite do laboratório");if(voice!=null)voice.stop();}};
        handler.postDelayed(deadline,config.listenMs+180000L);
        try{ensureVoice();voice.setLanguages(tag,tag,tag);voice.listen(selected);}
        catch(RuntimeException|LinkageError e){terminal(SpeechLabTrial.Outcome.TECHNICAL,null,"Falha ao iniciar: "+e.getClass().getSimpleName());if(voice!=null)voice.stop();}
    }

    private void ensureVoice(){
        if(voice!=null)return;
        voice=new LocalVoice(this,config,"economy",new LocalVoice.Listener(){
            public void state(String state,String detail){if(!busy)return;status.setText(detail);finish.setEnabled(voice!=null&&voice.canFinish());if("idle".equals(state))terminal(SpeechLabTrial.Outcome.TECHNICAL,null,detail);}
            public void failed(SpeechFailure kind,String detail){terminal(SpeechLabTrial.outcome(kind),null,detail);}
            public void partial(String text){if(!busy)return;status.setText("Ouvindo: "+text);finish.setEnabled(voice!=null&&voice.canFinish());}
            public void heard(VoiceTranscript transcript,String diagnostics){terminal(SpeechLabTrial.Outcome.SUCCESS,transcript,diagnostics);}
            public void spoken(){}public void interrupted(){}public void audioNotice(String detail){if(busy)status.setText(detail);}
        });
        voice.setFilters(getIntent().getBooleanExtra("audioFilters",true));voice.setBargeIn(false);voice.setRecordingCompatibility(getIntent().getBooleanExtra("recordingCompatibility",false));
    }

    private String installedCore(){try{return Long.toString(getPackageManager().getPackageInfo(getPackageName(),0).getLongVersionCode());}catch(PackageManager.NameNotFoundException ex){return "não informado";}}
    private void terminal(SpeechLabTrial.Outcome outcome,VoiceTranscript transcript,String diagnostics){
        SpeechLabTrial current=trial;if(current==null||!current.finish(outcome))return;
        trial=null;busy=false;if(deadline!=null){handler.removeCallbacks(deadline);deadline=null;}
        long elapsed=current.elapsed(SystemClock.elapsedRealtime());
        String heard=transcript==null?"":transcript.text;
        SpeechMetrics.Result metric=outcome==SpeechLabTrial.Outcome.SUCCESS?SpeechMetrics.compare(current.reference,heard):null;
        SpeechMetrics.Result strict=metric==null?null:SpeechMetrics.compareStrict(current.reference,heard);
        result.setText("Esperado: "+current.reference+"\nOuvido: "+heard+"\n"+(metric==null?outcome.name():metric.label()+" | com acentos: "+strict.label())+"\nTempo total "+elapsed+" ms\n"+diagnostics);
        saving=true;lock();status.setText("Salvando resultado local...");
        STORAGE.execute(()->{
            boolean saved=SpeechLabStore.add(getApplicationContext(),current,heard,transcript==null?"":transcript.language,metric,strict,elapsed,diagnostics);
            String report=SpeechLabStore.report(getApplicationContext());
            runOnUiThread(()->{if(isDestroyed())return;saving=false;unlock();history.setText(report);status.setText(saved?"Resultado registrado: "+outcome.name():"Histórico local não pôde ser salvo (limite ou erro).");});
        });
    }
    private void lock(){start.setEnabled(false);finish.setEnabled(busy&&voice!=null&&voice.canFinish());engine.setEnabled(false);language.setEnabled(false);reference.setEnabled(false);next.setEnabled(false);environment.setEnabled(false);clear.setEnabled(false);}
    private void unlock(){if(busy||saving){lock();return;}start.setEnabled(true);finish.setEnabled(false);engine.setEnabled(true);language.setEnabled(true);reference.setEnabled(true);next.setEnabled(true);environment.setEnabled(true);clear.setEnabled(true);}
    private void cancel(){if(trial==null)return;terminal(SpeechLabTrial.Outcome.CANCELLED,null,"Cancelado pelo usuário");if(voice!=null)voice.stop();}
    private void renderHistory(){STORAGE.execute(()->{String report=SpeechLabStore.report(getApplicationContext());runOnUiThread(()->{if(!isDestroyed()&&history!=null)history.setText(report);});});}
    private void clearHistory(){if(busy||saving)return;saving=true;lock();STORAGE.execute(()->{boolean ok=SpeechLabStore.clear(getApplicationContext());String report=SpeechLabStore.report(getApplicationContext());runOnUiThread(()->{if(isDestroyed())return;saving=false;unlock();history.setText(report);status.setText(ok?"Histórico apagado.":"Não foi possível apagar o histórico.");});});}
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){super.onRequestPermissionsResult(request,permissions,grants);if(request==PERM_MIC){if(grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED)begin();else status.setText("Permissão de microfone necessária.");}}
    @Override protected void onStop(){
        if(trial!=null)terminal(SpeechLabTrial.Outcome.INTERRUPTED,null,"Teste interrompido ao sair da tela");
        if(voice!=null){voice.close();voice=null;}
        busy=false;networkApproved=false;if(start!=null)unlock();super.onStop();
    }
}
