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
 * Motores locais (Gemma/Qwen) — missão OC-01 Rev 7, seção 6 (incremento 2):
 * concentração da gestão dos modelos de inteligência no aparelho — seleção
 * manual/automática, importação de GGUF com verificação SHA e perfil do
 * dispositivo. Lançada pelo hub "Motores de IA" (EnginesActivity) e pelas
 * configurações. O estado é persistido nas mesmas preferências
 * ("quant"/"autoBrain") consumidas pelo MainActivity, que recarrega a
 * seleção ao voltar (onResume). O fluxo de geração não é alterado — apenas
 * a gestão sai das configurações para cá, sem duplicação.
 */
public final class LocalEnginesActivity extends Activity {
    private static final int IMPORT_Q4=1, IMPORT_Q8=2, IMPORT_QWEN=3, IMPORT_CATALOG=4;
    private File dir;
    private ModuleStore modules;
    private boolean busy;
    private String pendingModelId="", pendingModelSha="";
    private String notice="";
    private LinearLayout page;
    private final java.util.concurrent.ExecutorService work=java.util.concurrent.Executors.newSingleThreadExecutor();
    private volatile boolean closed;

    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        dir=new File(getFilesDir(),"models");
        try{modules=new ModuleStore(this);}catch(Exception e){modules=null;android.util.Log.w("EleanorLocal","Conteúdo indisponível; usando catálogo padrão",e);}
        if(b!=null){pendingModelId=b.getString("pendingModelId","");pendingModelSha=b.getString("pendingModelSha","");}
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
    private boolean autoBrain(){return getPreferences(0).getBoolean("autoBrain",true);}
    private Models.Quant selected(){return config().modelCatalog.modelOrDefault(getPreferences(0).getString("quant","Q4_K_M"));}

    private void label(String t,int size){TextView v=new TextView(this);v.setText(t);v.setTextSize(size);page.addView(v);}
    private void button(String t,View.OnClickListener l){Button b=new Button(this);b.setText(t);b.setOnClickListener(l);page.addView(b);}

    private void render(){
        page.removeAllViews();
        label("Motores locais (Gemma/Qwen)",24);
        button("Voltar",v->finish());
        label("Modelos de inteligência que rodam no aparelho. A seleção é usada na geração offline e como fallback automático quando o motor online falhar.",14);
        label(modeLine(),14);
        button("Selecionar modelo",this::chooseModel);
        label("Importar (GGUF verificado)",19);
        button("Importar Gemma Q4_K_M",v->importModel(IMPORT_Q4));
        button("Importar Gemma Q8_0",v->importModel(IMPORT_Q8));
        button("Importar Qwen2.5-Coder 1.5B Q4_K_M",v->importModel(IMPORT_QWEN));
        button("Importar modelo do catálogo",this::pickCatalogModel);
        label(catalogLine(),14);
        label(profileLine(),14);
        if(!notice.isEmpty())label(notice,14);
        UiTheme.applyTree(page,UiSpec.load(this).theme);
    }

    private String modeLine(){
        Models.Quant s=selected();
        return autoBrain()?"Modo: automático — a Eleonor escolhe o modelo. Atual: "+s.label+"."
            :"Modo: manual — "+s.label+(Models.file(dir,s).isFile()?" (importado)":" (não importado — importe abaixo)");
    }

    private String catalogLine(){
        StringBuilder s=new StringBuilder("Catálogo:");
        for(Models.Quant q:config().modelCatalog.models()){
            File f=Models.file(dir,q);
            s.append("\n").append(q.label).append(": ").append(!f.isFile()?"não importado":NativeEngine.isResident(f.getAbsolutePath())?"residente":"standby (arquivo)");
        }
        return s.toString();
    }

    private String profileLine(){
        try{
            Models.Quant s=selected();
            File f=Models.file(dir,s);
            long resident=NativeEngine.isResident(f.getAbsolutePath())?f.length()/1048576:0;
            DeviceProfile p=DeviceStats.profile(this,s,resident,config().runtime.reserveMiB).constrained(config().runtime,s.qwen());
            ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();
            ((ActivityManager)getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(m);
            return "RAM disponível: "+m.availMem/1048576+" MiB | Perfil do dispositivo: "+p.label();
        }catch(Exception|LinkageError e){return "";}
    }

    private void chooseModel(){
        if(busy||closed)return;
        Models.Quant[] choices=config().modelCatalog.models();
        String[] labels=new String[choices.length+1];
        labels[0]="Automático — a Eleonor escolhe";
        for(int i=0;i<choices.length;i++)labels[i+1]=choices[i].label+(Models.file(dir,choices[i]).isFile()?" — importado":" — não importado");
        Models.Quant current=selected();
        new AlertDialog.Builder(this).setTitle("Modelo de inteligência").setSingleChoiceItems(labels,autoBrain()?0:ModelCatalog.index(choices,current)+1,(d,w)->{
            if(busy||closed){d.dismiss();return;}
            if(w==0){getPreferences(0).edit().putBoolean("autoBrain",true).apply();}
            else{
                Models.Quant pick=config().modelCatalog.findModel(choices[w-1].id);
                if(pick!=null&&pick.sha.equals(choices[w-1].sha))getPreferences(0).edit().putString("quant",pick.name()).putBoolean("autoBrain",false).apply();
            }
            d.dismiss();render();
        }).setNegativeButton("Cancelar",null).show();
    }

    private void importModel(int code){
        if(busy||closed)return;
        Runnable go=()->{
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i,code);
        };
        if(NativeEngine.residentCount()>0){
            new AlertDialog.Builder(this).setTitle("Modelo residente na memória")
                .setMessage("Importar descarrega o modelo residente antes de instalar o novo. Continuar?")
                .setPositiveButton("Continuar",(d,w)->go.run()).setNegativeButton("Cancelar",null).show();
            return;
        }
        go.run();
    }

    private void pickCatalogModel(){
        if(busy||closed)return;
        Models.Quant[] list=config().modelCatalog.models();
        String[] names=new String[list.length];
        for(int i=0;i<list.length;i++)names[i]=list[i].label;
        new AlertDialog.Builder(this).setTitle("Importar GGUF verificado").setItems(names,(dialog,which)->{
            Models.Quant q=config().modelCatalog.findModel(list[which].id);
            if(q==null||!q.sha.equals(list[which].sha)||busy||closed)return;
            pendingModelId=q.id;pendingModelSha=q.sha;
            importModel(IMPORT_CATALOG);
        }).setNegativeButton("Cancelar",null).show();
    }

    @Override protected void onActivityResult(int request,int code,Intent data){
        super.onActivityResult(request,code,data);
        if(code!=RESULT_OK||data==null||data.getData()==null||busy||closed)return;
        if(request!=IMPORT_Q4&&request!=IMPORT_Q8&&request!=IMPORT_QWEN&&request!=IMPORT_CATALOG)return;
        final Uri uri=data.getData();
        final Models.Quant q=request==IMPORT_Q4?Models.Quant.Q4_K_M:request==IMPORT_Q8?Models.Quant.Q8_0:request==IMPORT_QWEN?Models.Quant.QWEN_CODER_Q4_K_M:config().modelCatalog.findModel(pendingModelId);
        if(q==null||(request==IMPORT_CATALOG&&!q.sha.equals(pendingModelSha))){notice="Catálogo mudou; escolha o modelo novamente.";render();return;}
        pendingModelId="";pendingModelSha="";
        final Models.Quant[] allowed=config().modelCatalog.models();
        busy=true;notice="Verificando e importando GGUF...";render();
        work.execute(()->{
            String message;Models.Quant imported=null;
            try(InputStream in=getContentResolver().openInputStream(uri)){
                if(in==null)throw new java.io.IOException("Arquivo indisponível");
                NativeEngine.release();
                imported=Models.installMatching(in,dir,q,allowed);
                message="Importação validada: "+imported.label;
            }catch(Exception|LinkageError e){message="Falha na importação: "+e.getMessage();}
            final String msg=message;final Models.Quant actual=imported;
            runOnUiThread(()->{
                if(closed)return;
                if(actual!=null)getPreferences(0).edit().putString("quant",actual.name()).apply();
                busy=false;notice=msg;render();
                if(actual==null)new AlertDialog.Builder(this).setTitle("Falha na importação GGUF").setMessage(msg).setPositiveButton("OK",null).show();
            });
        });
    }

    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        state.putString("pendingModelId",pendingModelId);
        state.putString("pendingModelSha",pendingModelSha);
    }

    @Override protected void onDestroy(){closed=true;work.shutdownNow();super.onDestroy();}
}