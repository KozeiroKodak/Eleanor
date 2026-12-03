package io.github.kozeirokodak.eleanor;
import android.app.*;
import android.os.*;
import android.content.*;
import android.net.Uri;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

public final class MainActivity extends Activity {
    private static final ExecutorService WORK=Executors.newSingleThreadExecutor();
    private static final ExecutorService OTA_CHECK=Executors.newSingleThreadExecutor();
    private static final int PICK4=41, PICK8=42, PICK_VOICE=43, PICK_TINY=44,PICK_BASE=45,PICK_SMALL=46,PICK_QWEN=47,PICK_MODEL=48,PICK_SPEECH=49;
    private String pendingModelId="",pendingModelSha="",pendingSpeechId="",pendingSpeechSha="";
    private ScrollView home;
    private LinearLayout settings;
    private boolean settingsOpen;
    private TextView homeSummary,settingsFeedback,homeOta,settingsOta,robotOta;
    private UiRenderer homeUi,settingsUi;
    private static final int PERM_OTA=63;
    private OtaManifest pendingApk,permissionApk;
    private String pendingContent;
    private boolean manualOta,otaDialog,otaDownloading;
    private volatile boolean otaPause;
    private final ResearchTrace researchTrace=new ResearchTrace();
    private String otaMessage="OTA: verificando ao abrir";
    private Button speechSelect,cameraSelect,faceSelect;
    private CheckBox audioFiltersSetting,bargeSetting,faceDiagnosticSetting,reviewSpeechSetting;
    private Spinner cameraMode,faceMode,speechMode;
    private android.widget.FrameLayout container;
    private LinearLayout robot;
    private EyesView eyes;
    private TextView robotStatus,cameraStatus,robotAnswer,voiceTranscript;
    private String lastVoiceTrace="",lastSpokenLanguage=LanguagePolicy.DEFAULT,turnLanguage=LanguagePolicy.DEFAULT;
    private String inputLanguage(){return getPreferences(0).getString("inputLanguage",LanguagePolicy.AUTO);}
    private void setVoiceLanguage(){if(voice!=null)voice.setLanguages(inputLanguage(),lastSpokenLanguage,turnLanguage);}
    private void selectInputLanguage(){
        if(busy||listenPending||confirmingSpeech||(voice!=null&&voice.isActive()))return;
        String[] tags={LanguagePolicy.AUTO,"pt-BR","en-US","es-ES","fr-FR","de-DE","it-IT","ja-JP","ko-KR","zh-CN"};
        String[] labels={"Automático (quando suportado)","Português","English","Español","Français","Deutsch","Italiano","日本語","한국어","中文"};
        new AlertDialog.Builder(this).setTitle("Idioma da audição").setSingleChoiceItems(labels,java.util.Arrays.asList(tags).indexOf(inputLanguage()),(d,i)->{getPreferences(0).edit().putString("inputLanguage",tags[i]).apply();setVoiceLanguage();d.dismiss();}).setNegativeButton("Cancelar",null).show();
    }
    private boolean confirmingSpeech;
    private Button power,hear,voiceImport,whisperImport;
    private SpeechModels.Choice speechChoice;
    private TextView faceStatus,faceMetrics;private boolean cameraPermissionPending;
    private String eyePerformance="",visionPerformance="",voiceState="idle";
    private boolean visionLimited,visionCritical;
    private volatile boolean localResearchAnalysis;
    private void performance(boolean sample){
        if(!robotOn||eyes==null)return;
        if(sample){
            PowerManager pm=(PowerManager)getSystemService(POWER_SERVICE);
            int thermal=pm.getCurrentThermalStatus();
            visionLimited=thermal>=3||pm.isPowerSaveMode()||"economy".equals(sessionMode());visionCritical=thermal>=4;
        }
        boolean thinking=(inference&&!researchActive)||localResearchAnalysis||"thinking".equals(voiceState);
        if(sample&&!inference&&!busy&&!keepFor(0)){if(!NativeEngine.resident().isEmpty())releaseLater();if(voice!=null&&!voice.isActive())voice.releaseIdle();}
        boolean speaking="speaking".equals(voiceState)||"listening".equals(voiceState)||listenPending||"recognizing".equals(voiceState);
        eyes.performance(config().performance.fps(thinking,visionLimited));
        if(vision!=null)vision.load(speaking,thinking,visionLimited,visionCritical);
    }
    private void renderPerformance(){
        if(!robotOn||faceMetrics==null)return;
        String text=eyePerformance+(visionPerformance.isEmpty()?"":"\n"+visionPerformance);
        if(!text.contentEquals(faceMetrics.getText()))faceMetrics.setText(text);
    }
    private VisionController vision;
    private LocalVoice voice;
    private volatile boolean robotOn;private boolean autoListen,listenPending,networkSpeechApproved,networkSpeechDialog;private int microphoneRetries;
    private int listenTicket;
    private Switch automatic;
    private int robotGeneration;
    private static final int PERM_CAMERA=61,PERM_MIC=62;
    private TextView status, result;
    private EditText prompt;
    private Button import4,import8,importQwen,importCatalog,choose,run,stop,ota,revertModules,restoreModules;
    private volatile boolean busy, destroyed, cancelRequested, inference, researchActive;
    private AlertDialog searchSuggestionsDialog;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private volatile long peakPss,lowestRam;
    private volatile long sampleGeneration;
    private static final ScheduledExecutorService MONITOR=Executors.newSingleThreadScheduledExecutor();
    private ScheduledFuture<?> monitor;
    private final Runnable idleRelease=()->{if(!inference)releaseLater();};
    private volatile boolean foreground;
    private boolean autoOtaInFlight;
    private long otaBackoffMs=0;
    private ModuleStore modules;
    private final CognitiveTurn cognition=new CognitiveTurn();
    private ModuleConfig config(){return modules==null?ModuleConfig.defaults():modules.config();}
    private void acceptModules(String envelope){if(modules==null||envelope==null||robotOn||busy||!foreground)return;try{if(modules.activate(envelope)){cognition.clear();releaseLater();applyUi();refresh();maintenance("Conteúdo OTA atualizado sem reinstalar: "+modules.label());if(!otaMessage.startsWith("OTA: erro"))otaMessage="OTA: conteúdo aplicado — "+modules.label();}}catch(Exception e){otaMessage="OTA: erro — módulos: "+e.getMessage();maintenance(otaMessage);}}
    private void recoverModules(boolean restore){if(modules==null||busy||robotOn)return;try{boolean changed=restore?modules.restore():modules.rollback();if(changed){cognition.clear();releaseLater();}applyUi();refresh();maintenance(changed?modules.label():"Nenhuma revisão para "+(restore?"restaurar":"reverter"));}catch(Exception e){maintenance("Módulos: "+e.getMessage());}}
    private long lastOtaNotice;
    private final Runnable autoOta=new Runnable(){public void run(){if(!foreground||destroyed)return;if(!autoOtaInFlight&&!otaDownloading&&!busy&&!researchActive)checkOtaQuietly();handler.postDelayed(this,Math.max(config().integrations.otaPollMs,otaBackoffMs));}};
    private void beginSampling(){
        final long generation=++sampleGeneration;
        monitor=MONITOR.scheduleAtFixedRate(()->{
            if(!inference||destroyed||sampleGeneration!=generation)return;
            ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();
            ((ActivityManager)getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(m);
            long pss=Debug.getPss()/1024, available=m.availMem/1048576;
            if(!inference||destroyed||sampleGeneration!=generation)return;
            peakPss=Math.max(peakPss,pss);lowestRam=Math.min(lowestRam,available);
            PowerManager pm=(PowerManager)getSystemService(POWER_SERVICE);
            if(m.lowMemory||m.availMem<180L*1048576||pm.getCurrentThermalStatus()>=4){
                cancelRequested=true;try{NativeEngine.cancel();}catch(LinkageError ignored){}
            }
        },0,750,TimeUnit.MILLISECONDS);
    }
    private void endSampling(){
        ++sampleGeneration;
        if(monitor!=null){monitor.cancel(false);monitor=null;}
    }
    private Models.Quant selected;
    private boolean autoBrain;
    private String lastBrainReason="Seleção manual";
    private File dir;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        dir=new File(getFilesDir(),"models");
        try{modules=new ModuleStore(this);}catch(Exception e){android.util.Log.w("EleanorOTA","Módulos indisponíveis",e);}
        bindModelCatalog();autoBrain=getPreferences(0).getBoolean("autoBrain",true);
        if(state!=null){pendingModelId=state.getString("pendingModelId","");pendingModelSha=state.getString("pendingModelSha","");pendingSpeechId=state.getString("pendingSpeechId","");pendingSpeechSha=state.getString("pendingSpeechSha","");}
        LinearLayout main=page();
        heading(main,"Eleanor | Laboratório local",23);
        power=button(main,"Ligar Eleonor",v->enableRobot());
        button(main,"Configurações",v->showSettings());
        homeSummary=new TextView(this);main.addView(homeSummary);
        homeOta=otaLabel(main);
        prompt=new EditText(this);prompt.setHint("Mensagem em qualquer idioma");prompt.setMinLines(2);main.addView(prompt);
        run=button(main,"Executar inferência offline",v->infer());
        stop=button(main,"Cancelar inferência",v->{if(otaDownloading){otaPause=true;stop.setEnabled(false);otaMessage="OTA: pausando e salvando progresso...";renderOta();return;}cancelRequested=true;try{NativeEngine.cancel();}catch(LinkageError ignored){}});
        heading(main,"Resposta",18);
        result=new TextView(this);result.setTextIsSelectable(true);main.addView(result);
        homeUi=new UiRenderer(main,"home");home=scroll(main);

        settings=new LinearLayout(this);settings.setOrientation(LinearLayout.VERTICAL);
        LinearLayout settingsHeader=page();settingsHeader.setPadding(dp(16),dp(16),dp(16),0);
        heading(settingsHeader,"Configurações",23);
        button(settingsHeader,"Voltar ao laboratório",v->showHome());
        settingsOta=otaLabel(settingsHeader);
        settingsFeedback=new TextView(this);settingsFeedback.setTextIsSelectable(true);settingsFeedback.setVisibility(View.GONE);
        settingsFeedback.setMaxLines(4);settingsFeedback.setEllipsize(android.text.TextUtils.TruncateAt.END);settingsHeader.addView(settingsFeedback);
        settings.addView(settingsHeader,new LinearLayout.LayoutParams(-1,-2));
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
        import4=button(options,"Importar Gemma Q4_K_M",v->pick(PICK4));
        import8=button(options,"Importar Gemma Q8_0",v->pick(PICK8));
        importQwen=button(options,"Importar Qwen2.5-Coder 1.5B Q4_K_M",v->pick(PICK_QWEN));
        importCatalog=button(options,"Importar modelo do catálogo",v->pickCatalogModel());

        heading(options,"Voz e audição",19);
        speechSelect=button(options,"Selecionar motor de audição",v->selectSpeech());
        voiceImport=button(options,"Importar voz offline (Vosk PT ZIP)",v->pick(PICK_VOICE));
        whisperImport=button(options,"Importar Whisper",v->pickCatalogSpeech());
        button(options,"Laboratório de fala",v->{
            if(!busy&&!robotOn){
                Intent intent=new Intent(this,SpeechLabActivity.class)
                    .putExtra("speechChoice",speechChoice.name())
                    .putExtra("audioFilters",getPreferences(0).getBoolean("audioFilters",true))
                    .putExtra("recordingCompatibility",getPreferences(0).getBoolean("recordingCompatibility",false));
                startActivity(intent);
            }
        });
        TextView voiceHelp=new TextView(this);voiceHelp.setText("Audição: Vosk, Whisper ou serviço Google/Android. Offline estrito quando disponível; modo com rede exige autorização por sessão. Filtros do serviço são próprios. Síntese: voz offline no idioma de resposta, quando instalada.");options.addView(voiceHelp);
        reviewSpeechSetting=preference(options,"Conferir toda transcrição antes de enviar","reviewSpeech",true);
        audioFiltersSetting=preference(options,"Filtros de áudio (AEC/NS + DSP)","audioFilters",true);
        bargeSetting=preference(options,"Interrupção por voz (experimental)","bargeIn",false);
        TextView bargeHelp=new TextView(this);bargeHelp.setText("A interrupção por voz exige cancelamento de eco ativo. Desative se a Eleonor interromper a própria fala.");options.addView(bargeHelp);

        heading(options,"Visão e olhos",19);
        cameraSelect=button(options,"Selecionar câmera",v->selectVision(true));
        faceSelect=button(options,"Selecionar rastreamento facial",v->selectVision(false));
        faceDiagnosticSetting=preference(options,"Mostrar pontos faciais","faceDiagnostic",false);

        button(options,"Conectores",v->{if(!busy&&!robotOn)startActivity(new Intent(this,ConnectorsActivity.class));});
        button(options,"Plugins",v->{if(!busy&&!robotOn)startActivity(new Intent(this,PluginsActivity.class));});

        heading(options,"Atualizações",19);
        ota=button(options,"Verificar atualização OTA",v->checkOta());
        revertModules=button(options,"Reverter conteúdo OTA",v->recoverModules(false));
        restoreModules=button(options,"Restaurar conteúdo OTA",v->recoverModules(true));

        heading(options,"Informações do sistema",19);
        status=new TextView(this);status.setTextIsSelectable(true);options.addView(status);
        settingsUi=new UiRenderer(options,"settings");
        settings.addView(scroll(options),new LinearLayout.LayoutParams(-1,0,1f));
        container=new FrameLayout(this);
        container.addView(home,new FrameLayout.LayoutParams(-1,-1));
        container.addView(settings,new FrameLayout.LayoutParams(-1,-1));
        setContentView(container);applyUi();renderOta();
        if(state!=null&&state.getBoolean("settingsOpen",false))showSettings();else showHome();
    }
    private void bindModelCatalog(){selected=config().modelCatalog.modelOrDefault(getPreferences(0).getString("quant","Q4_K_M"));speechChoice=config().modelCatalog.speechOrDefault(getPreferences(0).getString("speechChoice","VOSK"));}
    private void applyUi(){
        bindModelCatalog();
        if(homeUi!=null)homeUi.apply(config().ui);
        if(settingsUi!=null)settingsUi.apply(config().ui);
    }
    private TextView otaLabel(LinearLayout parent){
        TextView t=new TextView(this);t.setTextSize(13);t.setPadding(0,dp(5),0,dp(5));
        t.setOnClickListener(v->{if(!robotOn)checkOta();});
        parent.addView(t);return t;
    }
    private void renderOta(){
        String msg=otaMessage;
        if(pendingApk!=null&&!otaDownloading)msg="OTA disponível: "+pendingApk.version+(robotOn?" — desligue Eleonor para instalar":" — toque para verificar/instalar")+(otaMessage.startsWith("OTA: erro")||otaMessage.startsWith("OTA: pausado")||otaMessage.startsWith("OTA: APK verificado")||permissionApk!=null?" | "+otaMessage:"");
        if(pendingContent!=null&&robotOn)msg+=" | Conteúdo aguardando fim da sessão";
        if(homeOta!=null)homeOta.setText(msg);
        if(settingsOta!=null)settingsOta.setText(msg);
        if(robotOta!=null){robotOta.setText(msg);robotOta.setVisibility(pendingApk!=null||pendingContent!=null||otaMessage.startsWith("OTA: erro")?View.VISIBLE:View.GONE);}
    }
    private LinearLayout page(){
        LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.VERTICAL);
        int pad=dp(16);r.setPadding(pad,pad,pad,pad);return r;
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private ScrollView scroll(LinearLayout r){ScrollView s=new ScrollView(this);s.setFillViewport(true);s.addView(r);return s;}
    private void heading(LinearLayout r,String label,int size){
        TextView t=new TextView(this);t.setText(label);t.setTextSize(size);
        t.setPadding(0,dp(size<23?18:0),0,dp(6));r.addView(t);
    }
    private CheckBox preference(LinearLayout r,String label,String key,boolean fallback){
        CheckBox b=new CheckBox(this);b.setText(label);b.setChecked(getPreferences(0).getBoolean(key,fallback));
        r.addView(b);b.setOnCheckedChangeListener((view,on)->getPreferences(0).edit().putBoolean(key,on).apply());return b;
    }
    private void showSettings(){
        if(robotOn)disableRobot();
        settingsOpen=true;home.setVisibility(View.GONE);settings.setVisibility(View.VISIBLE);refresh();
    }
    private void showHome(){
        settingsOpen=false;settings.setVisibility(View.GONE);home.setVisibility(View.VISIBLE);refresh();
    }
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);state.putBoolean("settingsOpen",settingsOpen&&!robotOn);state.putString("pendingModelId",pendingModelId);state.putString("pendingModelSha",pendingModelSha);state.putString("pendingSpeechId",pendingSpeechId);state.putString("pendingSpeechSha",pendingSpeechSha);
    }
    private void maintenance(String message){
        settingsFeedback.setText(message);settingsFeedback.setVisibility(View.VISIBLE);
    }
    private static final String[] CAMERA_LABELS={"Câmera frontal","Câmera traseira","Ambas","Câmeras desligadas"};
    private int cameraChoice(){return Math.max(0,Math.min(3,getPreferences(0).getInt("cameraMode",0)));}
    private int faceChoice(){return Math.max(0,Math.min(FaceTracker.LABELS.length-1,getPreferences(0).getInt("faceMode",FaceTracker.MLKIT)));}
    private void selectVision(boolean camera){
        if(busy||robotOn)return;
        String[] labels=camera?CAMERA_LABELS:FaceTracker.LABELS;
        new AlertDialog.Builder(this).setTitle(camera?"Câmera":"Rastreamento facial")
            .setSingleChoiceItems(labels,camera?cameraChoice():faceChoice(),(d,w)->{
                if(!busy&&!robotOn){getPreferences(0).edit().putInt(camera?"cameraMode":"faceMode",w).apply();refresh();}d.dismiss();
            }).setNegativeButton("Cancelar",null).show();
    }
    private String speechLabel(SpeechModels.Choice c,boolean settings){
        if(c.system())return c.label+(SystemSpeech.available(this,!c.network())?" — serviço disponível":" — indisponível");
        return c.label+(SpeechModels.ready(getFilesDir(),c)?(settings?" — importado":""):" — não importado");
    }
    private void selectSpeech(){
        if(busy||robotOn)return;
        SpeechModels.Choice[] choices=config().modelCatalog.speech();String[] labels=new String[choices.length];
        for(int i=0;i<choices.length;i++)labels[i]=speechLabel(choices[i],true);
        new AlertDialog.Builder(this).setTitle("Motor de audição").setSingleChoiceItems(labels,ModelCatalog.index(choices,speechChoice),(d,w)->{
            SpeechModels.Choice current=config().modelCatalog.findSpeech(choices[w].id);if(!busy&&!robotOn&&current!=null&&current.sha.equals(choices[w].sha)){speechChoice=current;getPreferences(0).edit().putString("speechChoice",speechChoice.name()).apply();refresh();}d.dismiss();
        }).setNegativeButton("Cancelar",null).show();
    }
    private Button button(LinearLayout r,String text,View.OnClickListener l) {
        Button b=new Button(this); b.setText(text); b.setOnClickListener(l); r.addView(b); return b;
    }
    private void save(){getPreferences(0).edit().putString("quant",selected.name()).apply();}
    private String ram(){
        ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();
        ((ActivityManager)getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(m);
        return "RAM disponível: "+m.availMem/1048576+" MiB / "+m.totalMem/1048576+" MiB | PSS: "+Debug.getPss()/1024+" MiB";
    }
    private String sessionMode(){String s=getPreferences(0).getString("sessionProfile",config().runtime.sessionMode);return java.util.Arrays.asList("economy","adaptive","continuous").contains(s)?s:config().runtime.sessionMode;}
    private void selectSessionProfile(){
        String[] modes={"economy","adaptive","continuous"};
        new AlertDialog.Builder(this).setTitle("Perfil global de recursos").setSingleChoiceItems(new String[]{"Econômico","Adaptativo","Contínuo"},java.util.Arrays.asList(modes).indexOf(sessionMode()),(d,w)->{
            getPreferences(0).edit().putString("sessionProfile",modes[w]).apply();releaseLater();refresh();d.dismiss();
        }).setNegativeButton("Cancelar",null).show();
    }
    private int brainSlots(File file){return DeviceStats.slots(this,config().runtime,sessionMode(),file);}
    private DeviceProfile profileFor(Models.Quant model){
        RuntimeSpec cfg=config().runtime;
        File file=Models.file(dir,model);
        long resident=NativeEngine.isResident(file.getAbsolutePath())?file.length()/1048576:0;
        DeviceProfile p=DeviceStats.profile(this,model,resident,cfg.reserveMiB).constrained(cfg,model.qwen());
        boolean keep=(robotOn||"continuous".equals(sessionMode()))&&p.allowed&&DeviceStats.retain(this,cfg,sessionMode(),resident>0?cfg.reserveMiB:Math.max(cfg.reserveMiB,p.minMiB+300));
        return p.withKeep(robotOn||"continuous".equals(sessionMode())?keep:p.keep&&!"economy".equals(sessionMode()));
    }
    private DeviceProfile profile(){return profileFor(selected);}
    private boolean keepFor(long extra){return (robotOn||"continuous".equals(sessionMode()))&&DeviceStats.retain(this,config().runtime,sessionMode(),extra);}
    private void scheduleBrainRelease(){
        handler.removeCallbacks(idleRelease);
        if(!foreground)return;
        if(robotOn&&keepFor(0))return;
        handler.postDelayed(idleRelease,robotOn?1000:selected.qwen()?config().runtime.qwenCacheMs:config().runtime.gemmaCacheMs);
    }
    private String installedVersion(){try{return getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception e){return "?";}}
    private void refresh(){
        boolean ready=Models.file(dir,selected).isFile();
        StringBuilder engines=new StringBuilder();for(Models.Quant q:config().modelCatalog.models()){
            File file=Models.file(dir,q);engines.append("\n").append(q.label).append(": ").append(!file.isFile()?"não importado":NativeEngine.isResident(file.getAbsolutePath())?"residente":"standby (arquivo)");
        }
        status.setText("Versão "+installedVersion()+"\n"+(modules==null?"Conteúdo padrão":modules.label())+"\n"+selected.label+" | "+(ready?"Importado":"Importe o GGUF correspondente")+"\n"+ram()+"\nABI: "+String.join(", ",Build.SUPPORTED_ABIS)+"\n"+profile().label()+"\n"+lastBrainReason+" | Perfil "+sessionMode()+" | "+(NativeEngine.resident().isEmpty()?"Standby":"Residentes: "+NativeEngine.residentCount()+" · "+new File(NativeEngine.resident()).getName())+engines);
        import4.setEnabled(!busy); import8.setEnabled(!busy); importQwen.setEnabled(!busy); importCatalog.setEnabled(!busy); choose.setEnabled(!busy); run.setEnabled(!busy);
        stop.setText(otaDownloading?"Pausar download OTA":"Cancelar inferência");stop.setEnabled(inference||(otaDownloading&&!otaPause));stop.setVisibility(inference||otaDownloading?View.VISIBLE:View.GONE);
        ota.setEnabled(!busy);power.setEnabled(!busy);voiceImport.setEnabled(!busy);whisperImport.setEnabled(!busy);
        revertModules.setEnabled(!busy);restoreModules.setEnabled(!busy);
        speechSelect.setEnabled(!busy);cameraSelect.setEnabled(!busy);faceSelect.setEnabled(!busy);
        reviewSpeechSetting.setChecked(getPreferences(0).getBoolean("reviewSpeech",true));
        audioFiltersSetting.setChecked(getPreferences(0).getBoolean("audioFilters",true));
        bargeSetting.setChecked(getPreferences(0).getBoolean("bargeIn",false));
        faceDiagnosticSetting.setChecked(getPreferences(0).getBoolean("faceDiagnostic",false));
        audioFiltersSetting.setEnabled(!busy&&config().audioFilters);bargeSetting.setEnabled(!busy&&config().audioFilters);
        refreshRobotSpeech();performance(false);
        homeSummary.setText("Versão "+installedVersion()+" | "+selected.label+(ready?"":" — não importado"));
        choose.setText("Modelo de inteligência — "+(autoBrain?"automático":"manual")+"\n"+selected.label);
        speechSelect.setText("Motor de audição\n"+speechLabel(speechChoice,false));
        cameraSelect.setText("Câmera\n"+CAMERA_LABELS[cameraChoice()]);
        faceSelect.setText("Rastreamento facial\n"+FaceTracker.LABELS[faceChoice()]);
        StringBuilder imported=new StringBuilder("Whisper: ");for(SpeechModels.Choice c:config().modelCatalog.speech())if(c.whisper())imported.append(c.name()).append(SpeechModels.ready(getFilesDir(),c)?" ✓ ":" — ");whisperImport.setText("Importar Whisper\n"+imported);
        voiceImport.setText(VoiceModel.ready(getFilesDir())?"Voz offline importada — substituir ZIP":"Importar voz offline (Vosk PT ZIP)");
        if(foreground&&!busy&&!robotOn)handler.post(this::drainOta);
    }
    private void pickCatalogModel(){
        if(busy||robotOn)return;
        Models.Quant[] list=config().modelCatalog.models();String[] names=new String[list.length];for(int i=0;i<list.length;i++)names[i]=list[i].label;
        new AlertDialog.Builder(this).setTitle("Importar GGUF verificado").setItems(names,(dialog,which)->{
            Models.Quant q=config().modelCatalog.findModel(list[which].id);if(q==null||!q.sha.equals(list[which].sha)||busy||robotOn)return;
            pendingModelId=q.id;pendingModelSha=q.sha;pick(PICK_MODEL);
        }).setNegativeButton("Cancelar",null).show();
    }
    private void pickCatalogSpeech(){
        if(busy||robotOn)return;
        SpeechModels.Choice[] list=java.util.Arrays.stream(config().modelCatalog.speech()).filter(SpeechModels.Choice::whisper).toArray(SpeechModels.Choice[]::new);
        String[] names=new String[list.length];for(int i=0;i<list.length;i++)names[i]=list[i].label;
        new AlertDialog.Builder(this).setTitle("Importar modelo Whisper").setItems(names,(dialog,which)->{
            SpeechModels.Choice c=config().modelCatalog.findSpeech(list[which].id);if(c==null||!c.whisper()||!c.sha.equals(list[which].sha)||busy||robotOn)return;
            pendingSpeechId=c.id;pendingSpeechSha=c.sha;pick(PICK_SPEECH);
        }).setNegativeButton("Cancelar",null).show();
    }
    private void pick(int code){
        if(busy||robotOn||destroyed)return;
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT); i.setType("*/*"); i.addCategory(Intent.CATEGORY_OPENABLE); startActivityForResult(i,code);
    }
    @Override protected void onActivityResult(int request,int code,Intent data){
        super.onActivityResult(request,code,data);
        if(request==PERM_OTA){OtaManifest r=permissionApk;permissionApk=null;if(r!=null&&getPackageManager().canRequestPackageInstalls())handler.post(()->downloadOta(new OtaUpdater(this),r));else{otaMessage="OTA: erro — permissão de instalação não concedida";renderOta();}return;}
        if((request>=PICK_TINY&&request<=PICK_SMALL)||request==PICK_SPEECH){
            if(code==RESULT_OK&&data!=null&&data.getData()!=null&&!busy){
                final SpeechModels.Choice choice=request==PICK_SPEECH?config().modelCatalog.findSpeech(pendingSpeechId):SpeechModels.Choice.values()[request-PICK_TINY+1];
                if(choice==null||!choice.whisper()||(request==PICK_SPEECH&&!choice.sha.equals(pendingSpeechSha))){maintenance("Catálogo mudou; escolha o modelo novamente.");return;}
                pendingSpeechId="";pendingSpeechSha="";
                final Uri uri=data.getData();busy=true;refresh();maintenance("Validando "+choice.label+"...");
                WORK.execute(()->{String message;try(InputStream in=getContentResolver().openInputStream(uri)){
                    if(in==null)throw new IOException("Arquivo indisponível");SpeechModels.install(in,getFilesDir(),choice);message="Modelo validado: "+choice.label;
                }catch(Exception e){message="Falha na importação: "+e.getMessage();}
                    final String msg=message;runOnUiThread(()->{if(!destroyed){busy=false;maintenance(msg);refresh();}});
                });
            }return;
        }
        if(request==PICK_VOICE){
            if(code==RESULT_OK&&data!=null&&data.getData()!=null&&!busy){
                Uri uri=data.getData();busy=true;refresh();maintenance("Importando modelo de audição...");
                WORK.execute(()->{String msg;try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("Arquivo indisponível");VoiceModel.install(in,getFilesDir());msg="Modelo de voz importado.";}catch(Exception e){msg="Voz: "+e.getMessage();}final String s=msg;runOnUiThread(()->{if(!destroyed){busy=false;maintenance(s);refresh();}});});
            }return;
        }
        if(code!=RESULT_OK||data==null||data.getData()==null||busy||(request!=PICK4&&request!=PICK8&&request!=PICK_QWEN&&request!=PICK_MODEL))return;
        final Uri uri=data.getData(); final Models.Quant q=request==PICK_MODEL?config().modelCatalog.findModel(pendingModelId):request==PICK4?Models.Quant.Q4_K_M:request==PICK8?Models.Quant.Q8_0:Models.Quant.QWEN_CODER_Q4_K_M;
        if(q==null||(request==PICK_MODEL&&!q.sha.equals(pendingModelSha))){maintenance("Catálogo mudou; escolha o modelo novamente.");return;}
        pendingModelId="";pendingModelSha="";
        final Models.Quant[] allowedModels=config().modelCatalog.models();
        busy=true; refresh(); stop.setEnabled(false); maintenance("Verificando e importando GGUF...");
        WORK.execute(()->{
            String message; Models.Quant imported=null;
            try(InputStream in=getContentResolver().openInputStream(uri)){
                if(in==null)throw new IOException("Arquivo indisponível");
                NativeEngine.release(); imported=Models.installMatching(in,dir,q,allowedModels); message="Importação validada: "+imported.label;
            }catch(Exception|LinkageError e){message="Falha na importação: "+e.getMessage();}
            final String msg=message; final Models.Quant actual=imported;
            runOnUiThread(()->{if(destroyed)return; if(actual!=null){selected=actual;save();} busy=false; maintenance(msg);refresh();if(actual==null)new AlertDialog.Builder(this).setTitle("Falha na importação GGUF").setMessage(msg).setPositiveButton("OK",null).show();});
        });
    }
    private void checkOtaQuietly(){requestOta(false);}
    private void checkOta(){requestOta(true);}
    private void requestOta(boolean manual){
        if(destroyed||otaDownloading)return;
        if(!manual&&(busy||researchActive))return;
        if(manual){manualOta=true;lastOtaNotice=0;}
        if(autoOtaInFlight){if(manual){otaMessage="OTA: consultando (consulta já iniciada)";renderOta();}return;}
        autoOtaInFlight=true;
        if(manual){otaMessage="OTA: consultando canal...";renderOta();}
        OtaUpdater updater=new OtaUpdater(this);
        OTA_CHECK.execute(()->{
            OtaManifest found=null;String content=null,apkError=null,contentError=null;
            try{found=updater.check(manual);}catch(Exception e){apkError=e.toString();android.util.Log.w("EleanorOTA","APK",e);}
            try{if(modules!=null)content=modules.fetch(manual);}catch(Exception e){contentError=e.toString();android.util.Log.w("EleanorOTA","Módulos",e);}
            final OtaManifest release=found;final String envelope=content,ae=apkError,ce=contentError;
            runOnUiThread(()->{
                autoOtaInFlight=false;if(destroyed)return;
                if(release!=null&&(pendingApk==null||release.code>=pendingApk.code))pendingApk=release;
                if(envelope!=null)pendingContent=envelope;
                String error=ae!=null?ae:ce;
                otaMessage=error!=null?"OTA: erro — "+error:pendingApk!=null?"OTA: APK disponível":pendingContent!=null?"OTA: conteúdo disponível":"OTA: nenhuma atualização | "+java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(new java.util.Date());
