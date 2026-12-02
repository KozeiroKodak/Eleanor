package io.github.kozeirokodak.eleanor;
import java.io.*;
import java.util.zip.*;
final class VoiceModel {
    static File location(File files){return new File(files,"vosk-pt-0.3");}
    static boolean ready(File files){return new File(location(files),".ready").isFile();}
    static void delete(File f){File[] list=f.listFiles();if(list!=null)for(File x:list)delete(x);f.delete();}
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
            if(!new File(tmp,"am/final.mdl").isFile()||!new File(tmp,"conf/model.conf").isFile()||(!new File(tmp,"graph/HCLr.fst").isFile()&&!new File(tmp,"graph/HCLG.fst").isFile()))throw new IOException("Modelo incompleto");
            new File(tmp,".ready").createNewFile();
            if(dest.exists())delete(dest);
            if(!tmp.renameTo(dest))throw new IOException("Falha ao ativar modelo");
        }finally{delete(tmp);}
    }
}
