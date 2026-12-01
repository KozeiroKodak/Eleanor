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
    private static final int PICK4=41, PICK8=42;
    private TextView status, result;
    private EditText prompt;
    private Button import4,import8,choose,run,stop,ota;
    private volatile boolean busy, destroyed, cancelRequested;
    private Models.Quant selected;
    private File dir;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        dir=new File(getFilesDir(),"models");
        try { selected=Models.Quant.valueOf(getPreferences(0).getString("quant","Q4_K_M")); }
        catch(Exception e) { selected=Models.Quant.Q4_K_M; }
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(16*getResources().getDisplayMetrics().density); root.setPadding(pad,pad,pad,pad);
        TextView title=new TextView(this); title.setText("Eleanor | Laboratório local"); title.setTextSize(23); root.addView(title);
        status=new TextView(this); root.addView(status);
        import4=button(root,"Importar Gemma Q4_K_M",v->pick(PICK4));
        import8=button(root,"Importar Gemma Q8_0",v->pick(PICK8));
        choose=button(root,"Alternar modelo",v->{ selected=selected==Models.Quant.Q4_K_M?Models.Quant.Q8_0:Models.Quant.Q4_K_M; save(); refresh(); });
        prompt=new EditText(this); prompt.setHint("Mensagem em português"); prompt.setMinLines(2); root.addView(prompt);
        run=button(root,"Executar inferência offline",v->infer());
        stop=button(root,"Cancelar inferência",v->{cancelRequested=true;try{NativeEngine.cancel();}catch(LinkageError ignored){}});
        ota=button(root,"Verificar atualização OTA",v->checkOta());
        result=new TextView(this); result.setTextIsSelectable(true); root.addView(result);
        ScrollView scroll=new ScrollView(this); scroll.addView(root); setContentView(scroll); refresh();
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
    private void refresh(){
        boolean ready=Models.file(dir,selected).isFile();
        status.setText(selected.name()+" | "+(ready?"Importado":"Importe o GGUF correspondente")+"\n"+ram()+"\nABI: "+String.join(", ",Build.SUPPORTED_ABIS));
        import4.setEnabled(!busy); import8.setEnabled(!busy); choose.setEnabled(!busy); run.setEnabled(!busy&&ready);
        stop.setEnabled(busy); ota.setEnabled(!busy);
    }
    private void pick(int code){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT); i.setType("*/*"); i.addCategory(Intent.CATEGORY_OPENABLE); startActivityForResult(i,code);
    }
    @Override protected void onActivityResult(int request,int code,Intent data){
        super.onActivityResult(request,code,data);
        if(code!=RESULT_OK||data==null||data.getData()==null||busy||(request!=PICK4&&request!=PICK8))return;
        final Uri uri=data.getData(); final Models.Quant q=request==PICK4?Models.Quant.Q4_K_M:Models.Quant.Q8_0;
        busy=true; refresh(); stop.setEnabled(false); result.setText("Verificando e importando GGUF...");
        WORK.execute(()->{
            String message; boolean ok=false;
            try(InputStream in=getContentResolver().openInputStream(uri)){
                if(in==null)throw new IOException("Arquivo indisponível");
                Models.install(in,dir,q); ok=true; message="Importação validada: "+q.name();
            }catch(Exception e){message="Falha na importação: "+e.getMessage();}
            final String msg=message; final boolean success=ok;
            runOnUiThread(()->{if(destroyed)return; if(success){selected=q;save();} busy=false; result.setText(msg);refresh();});
        });
    }
    private void checkOta(){
        busy=true; refresh(); stop.setEnabled(false); result.setText("Consultando canal OTA...");
        OtaUpdater updater=new OtaUpdater(this);
        WORK.execute(()->{
            try{
                OtaManifest release=updater.check();
                runOnUiThread(()->{
                    if(destroyed)return;
                    busy=false; refresh();
                    if(release==null){result.setText("Nenhuma atualização disponível.");return;}
                    result.setText("Atualização "+release.version+" disponível.");
                    new AlertDialog.Builder(this).setTitle("Atualização "+release.version)
                      .setMessage("Baixar "+(release.size/1048576)+" MiB? Os modelos importados permanecem no app.")
                      .setNegativeButton("Cancelar",null).setPositiveButton("Baixar",(d,w)->downloadOta(updater,release)).show();
                });
            }catch(Exception e){runOnUiThread(()->{if(destroyed)return;busy=false;refresh();result.setText("OTA: "+e.getMessage());});}
        });
    }
    private void downloadOta(OtaUpdater updater,OtaManifest release){
        if(!getPackageManager().canRequestPackageInstalls()){
            result.setText("Autorize instalação de aplicativos por Eleanor e verifique a atualização novamente.");
            try{startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));}
            catch(Exception e){result.setText("Permissão de instalação indisponível: "+e.getMessage());}
            return;
        }
        busy=true;refresh();stop.setEnabled(false);result.setText("Baixando e verificando APK...");
        WORK.execute(()->{
            try{
                File apk=updater.download(release);
                runOnUiThread(()->{
                    if(destroyed)return;
                    busy=false;refresh();result.setText("APK verificado. Confirme a instalação.");
                    try{updater.install(apk);}catch(Exception e){result.setText("Instalação: "+e.getMessage());}
                });
            }catch(Exception e){runOnUiThread(()->{if(destroyed)return;busy=false;refresh();result.setText("OTA: "+e.getMessage());});}
        });
    }
    private void infer(){
        String msg=prompt.getText().toString().trim();
        if(msg.isEmpty()||msg.getBytes(StandardCharsets.UTF_8).length>4096){result.setText("Digite uma mensagem de até 4096 bytes.");return;}
        ActivityManager.MemoryInfo mem=new ActivityManager.MemoryInfo();
        ((ActivityManager)getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(mem);
        if(mem.lowMemory||mem.availMem<450L*1024*1024){result.setText("RAM insuficiente para iniciar o teste. Feche outros aplicativos.");return;}
        final File model=Models.file(dir,selected); final String before=ram();
        busy=true; cancelRequested=false; refresh(); result.setText("Carregando modelo e gerando resposta...");
        WORK.execute(()->{
            String out;
            try{
                NativeEngine.reset();
                if(cancelRequested||destroyed)throw new IllegalStateException("Cancelado");
                byte[] response=NativeEngine.run(model.getAbsolutePath().getBytes(StandardCharsets.UTF_8),msg.getBytes(StandardCharsets.UTF_8),4);
                out=new String(response,StandardCharsets.UTF_8);
            }catch(Exception|LinkageError e){out="Falha de inferência: "+e.getMessage();}
            final String answer=out;
            runOnUiThread(()->{if(destroyed)return; busy=false; result.setText(answer+"\n\nAntes: "+before+"\nDepois: "+ram());refresh();});
        });
    }
    @Override protected void onDestroy(){
        destroyed=true; cancelRequested=true;
        if(busy){try{NativeEngine.cancel();}catch(LinkageError ignored){}}
        super.onDestroy();
    }
}
