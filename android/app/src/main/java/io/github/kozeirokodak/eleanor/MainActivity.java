package io.github.kozeirokodak.eleanor;
import android.app.*;
import android.os.*;
import android.content.*;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import androidx.core.content.FileProvider;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
public final class MainActivity extends Activity {
    private static final int PICK4=41,PICK8=42,PICK_VOICE=43,PICK_QWEN=44,PICK_CATALOG_MODEL=45,PICK_CATALOG_SPEECH=46;
    private TextView result,promptStatus;
    private EditText prompt;
    private Button run,stop,power,choose,import4,import8,importQwen,importCatalog,speechSelect,voiceImport,whisperImport;
    private CheckBox reviewSpeechSetting,audioFiltersSetting,bargeSetting,faceDiagnosticSetting;
    private Speech.Choice speechChoice=Speech.Choice.VOSK;
    private final ExecutorService pool=Executors.newSingleThreadExecutor();
    private volatile boolean busy,cancelRequested,robotOn,networkSpeechApproved;
    private Models.Quant selected;
    private boolean autoBrain=true;
    private String lastBrainReason="Seleção automática",lastSpeechReason="Seleção automática";
    private String pendingModelId="",pendingModelSha="",pendingSpeechId="",pendingSpeechSha="";
    private ScrollView home;
    private LinearLayout settings;
    private boolean settingsOpen;
    private TextView homeSummary,settingsFeedback,homeOta,settingsOta,robotOta;
    private UiRenderer homeUi,settingsUi;
    private Switch onlineToggle;
    private static final int PERM_OTA=63;
    private OtaManifest pendingApk,permissionApk;
    private String pendingContent;
    private boolean manualOta,otaDialog,otaDownloading;
    private long lastOtaNotice;
    private String otaMessage="OTA: ainda não verificado";
    private volatile boolean otaPause;
    private OtaExpressStateStore express;
    private long modulesRevision;
    private Spinner cameraMode,faceMode,speechMode;
    private android.widget.FrameLayout container;
    private LinearLayout robot;
    private EyesView eyes;
    private TextView robotStatus,cameraStatus,robotAnswer,voiceTranscript;
    private String lastVoiceTrace="",lastSpokenLanguage=LanguagePolicy.DEFAULT,turnLanguage=LanguagePolicy.DEFAULT;
    private String inputLanguage(){return getPreferences(0).getString("inputLanguage",LanguagePolicy.AUTO);}
    private void setVoiceLanguage(){if(voice!=null)voice.setLanguages(inputLanguage(),lastSpokenLanguage,turnLanguage);}
    private final Voice.Listener voiceListener=new Voice.Listener(){
        public void onPartial(String text){runOnUiThread(()->{if(voiceTranscript!=null)voiceTranscript.setText(text);});}
        public void onResult(String text,float confidence){runOnUiThread(()->{lastVoiceTrace="Voz: "+text;if(voiceTranscript!=null)voiceTranscript.setText(text);handleVoice(text,confidence);});}
        public void onError(String message){runOnUiThread(()->{lastVoiceTrace=message;if(voiceTranscript!=null)voiceTranscript.setText(message);});}
    };
    private Voice voice;
    private FaceTracker face;
    private VisionCapture vision;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        selected=Models.DEFAULT;
        express=new OtaExpressStateStore(this);
        bindModelCatalog();autoBrain=getPreferences(0).getBoolean("autoBrain",true);
        if(state!=null){pendingModelId=state.getString("pendingModelId","");pendingModelSha=state.getString("pendingModelSha","");pendingSpeechId=state.getString("pendingSpeechId","");pendingSpeechSha=state.getString("pendingSpeechSha","");}
        LinearLayout main=page();
        heading(main,"Eleanor | Laboratório local",23);
        power=button(main,"Ligar Eleonor",v->enableRobot());
        button(main,"Configurações",v->showSettings());
        homeSummary=new TextView(this);main.addView(homeSummary);
        homeOta=otaLabel(main);
        prompt=new EditText(this);prompt.setHint("Mensagem em qualquer idioma");prompt.setMinLines(2);main.addView(prompt);
        run=button(main,"Enviar mensagem",v->infer());
        stop=button(main,"Cancelar inferência",v->{if(otaDownloading){otaPause=true;stop.setEnabled(false);otaMessage="OTA: pausando e salvando progresso...";renderOta();return;}cancelRequested=true;try{NativeEngine.cancel();}catch(LinkageError ignored){}});
        heading(main,"Resposta",19);
        result=new TextView(this);result.setTextIsSelectable(true);main.addView(result);
        homeUi=new UiRenderer(main,"home");
        LinearLayout homePage=page();onlineToggle=new Switch(this);onlineToggle.setText("Eleonor online");
        onlineToggle.setPadding(dp(16),dp(8),dp(16),dp(8));
        onlineToggle.setChecked(OnlineEngine.enabled(OnlineResearch.prefs(this)));
        onlineToggle.setOnCheckedChangeListener((v,on)->{
            OnlineResearch.prefs(this).edit().putBoolean(OnlineMode.KEY,on).apply();
            if(!on){networkSpeechApproved=false;if(voice!=null)voice.stop();}
        });
        homePage.addView(onlineToggle);
        TextView onlineHelp=new TextView(this);onlineHelp.setText("ON envia perguntas públicas ao motor online; falhas usam o local. Configure o motor em Plugins. OFF mantém a conversa offline.");onlineHelp.setPadding(dp(16),0,dp(16),dp(8));homePage.addView(onlineHelp);
        homePage.addView(main);home=scroll(homePage);

        settings=new LinearLayout(this);settings.setOrientation(LinearLayout.VERTICAL);
        LinearLayout options=page();options.setPadding(dp(16),0,dp(16),dp(16));

        heading(options,"Inteligência",19);
        choose=button(options,"Selecionar modelo de inteligência",v->{
            if(busy)return;
            Models.Quant[] choices=config().modelCatalog.models();String[] labels=new String[choices.length+1];
            labels[0]="Automático — Eleonor escolhe";
            for(int i=0;i<choices.length;i++)labels[i+1]=choices[i].label+(Models.file(dir,choices[i]).isFile()?" — importado":" — não importado");
            new AlertDialog.Builder(this).setTitle("Modelo de inteligência").setSingleChoiceItems(labels,autoBrain?0:ModelCatalog.index(choices,selected)+1,(d,w)->{
                if(!busy){
                    if(w==0){autoBrain=true;lastBrainReason="Seleção automática";}
                    else{Models.Quant current=config().modelCatalog.findModel(choices[w-1].id);
                        if(current!=null&&current.sha.equals(choices[w-1].sha)){autoBrain=false;selected=current;save();lastBrainReason="Seleção manual";}}
                    getPreferences(0).edit().putBoolean("autoBrain",autoBrain).apply();refresh();
                }d.dismiss();
            }).setNeutralButton("Perfil global",(d,w)->selectSessionProfile()).setNegativeButton("Cancelar",null).show();
        });
