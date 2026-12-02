package io.github.kozeirokodak.eleanor;
import java.io.*;
import java.util.zip.*;
final class VoiceModel {
    static File location(File files){return new File(files,"vosk-pt-0.3");}
    static boolean ready(File files){return new File(location(files),".ready").isFile();}
    static void delete(File f){File[] list=f.listFiles();if(list!=null)for(File x:list)delete(x);f.delete();}
    private static boolean has(File root,String... names){for(String n:names){File f=new File(root,n);if(!f.isFile()||f.length()==0)return false;}return true;}
    static void install(InputStream in,File files)throws IOException{
        File dest=location(files),tmp=new File(files,"vosk-import.tmp");delete(tmp);
        if(!tmp.mkdirs())throw new IOException("Pasta de voz indisponível");
        long total=0;int entries=0;
        try{
            try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(in))){
                ZipEntry e;byte[] b=new byte[65536];
                while((e=zip.getNextEntry())!=null){
                    if(++entries>2048)throw new IOException("ZIP muito grande");
                    String name=e.getName();
                    String prefix="vosk-model-small-pt-0.3/";
                    if(name.equals(prefix))continue;
                    if(!name.startsWith(prefix))throw new IOException("Use o ZIP português Vosk 0.3");
                    File out=new File(tmp,name.substring(prefix.length()));
                    if(!out.getCanonicalPath().startsWith(tmp.getCanonicalPath()+File.separator))throw new IOException("Caminho inválido no ZIP");
                    if(e.isDirectory()){if(!out.isDirectory()&&!out.mkdirs())throw new IOException("Pasta inválida");continue;}
                    File par=out.getParentFile();if(!par.isDirectory()&&!par.mkdirs())throw new IOException("Pasta inválida");
                    try(FileOutputStream stream=new FileOutputStream(out)){
                        int n;while((n=zip.read(b))!=-1){total+=n;if(total>180L*1024*1024)throw new IOException("Modelo grande demais");stream.write(b,0,n);}
                    }
                }
            }
            boolean legacy=has(tmp,"final.mdl","mfcc.conf","HCLr.fst","Gr.fst","disambig_tid.int");
            boolean modern=has(tmp,"am/final.mdl","conf/model.conf")&&(has(tmp,"graph/HCLG.fst")||has(tmp,"graph/HCLr.fst","graph/Gr.fst"));
            if(!legacy&&!modern)throw new IOException("Modelo incompleto");
            new File(tmp,".ready").createNewFile();
            if(dest.exists())delete(dest);
            if(!tmp.renameTo(dest))throw new IOException("Falha ao ativar modelo");
        }finally{delete(tmp);}
    }
}
