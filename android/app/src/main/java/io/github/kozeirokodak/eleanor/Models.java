package io.github.kozeirokodak.eleanor;
import java.io.*;
import java.nio.file.*;
import java.security.*;
final class Models {
    static final class Quant {
        static final Quant Q4_K_M=new Quant("Q4_K_M","c866c9f113f2e9aa2225c5997ede437392b8fa844ba5db9e4c77e315ffe20800","Gemma 270M Q4_K_M",350000000L,false,false,true);
        static final Quant Q8_0=new Quant("Q8_0","2fd6d1f8cf6b0b09a24c3b85af5c76cced2de37de8436fab96a6126a8a52a703","Gemma 270M Q8_0",350000000L,false,true,true);
        static final Quant QWEN_CODER_Q4_K_M=new Quant("QWEN_CODER_Q4_K_M","cc324af070c2ecbfd324a30884d2f951a7ff756aba85cb811a6ec436933bb046","Qwen2.5-Coder 1.5B Q4_K_M",1200000000L,true,true,true);
        final String id,sha,label; final long maxBytes;private final boolean qwen,heavy,builtin;
        private Quant(String id,String sha,String label,long maxBytes,boolean qwen,boolean heavy,boolean builtin){this.id=id;this.sha=sha;this.label=label;this.maxBytes=maxBytes;this.qwen=qwen;this.heavy=heavy;this.builtin=builtin;}
        String name(){return id;}boolean qwen(){return qwen;}boolean heavy(){return heavy;}
        String filename(){return builtin?id+".gguf":id+"-"+sha+".gguf";}
        static Quant[] values(){return new Quant[]{Q4_K_M,Q8_0,QWEN_CODER_Q4_K_M};}
        static Quant valueOf(String id){for(Quant q:values())if(q.id.equals(id))return q;throw new IllegalArgumentException("Modelo desconhecido");}
        static Quant additional(String id,String sha,String label,long maxBytes,String family){
            if(!id.matches("[A-Z][A-Z0-9_]{1,39}")||!sha.matches("[0-9a-f]{64}")||!("gemma3".equals(family)||"qwen2".equals(family))||maxBytes<1000000L||maxBytes>("qwen2".equals(family)?1200000000L:350000000L))throw new IllegalArgumentException("GGUF inválido");
            for(Quant q:values())if(q.id.equals(id))throw new IllegalArgumentException("ID reservado");
            return new Quant(id,sha,label,maxBytes,"qwen2".equals(family),true,false);
        }
    }
    static boolean acceptsHash(Quant q,String hash){
        return q.sha.equals(hash)||q==Quant.Q4_K_M&&"b1baabd6b729e4041822220d3e648e00d99cac5df86b10dffb77bcccf0688e39".equals(hash);
    }
    static File file(File dir, Quant quant) { return new File(dir,quant.filename()); }
    static void install(InputStream in, File dir, Quant q) throws Exception {installMatching(in,dir,q,new Quant[]{q});}
    static Quant installMatching(InputStream in,File dir,Quant preferred,Quant[] candidates)throws Exception{
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Pasta indisponivel");
        long max=preferred.maxBytes;for(Quant q:candidates)max=Math.max(max,q.maxBytes);
        if(dir.getUsableSpace()<32L*1048576)throw new IOException("Espaço insuficiente para importar GGUF");
        File tmp=File.createTempFile("model-", ".part",dir);
        try {
            MessageDigest md=MessageDigest.getInstance("SHA-256");
            long total=0,nextSpaceCheck=8L*1048576;
            try (FileOutputStream out=new FileOutputStream(tmp)) {
                byte[] buffer=new byte[65536]; int n;
                while ((n=in.read(buffer))!=-1) {
                    if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Importacao cancelada");
                    total+=n;
                    if(total>max)throw new IOException("Arquivo maior que o catálogo permite");
                    if(total>=nextSpaceCheck){if(dir.getUsableSpace()<16L*1048576)throw new IOException("Espaço insuficiente durante importação");nextSpaceCheck=total+8L*1048576;}
                    md.update(buffer,0,n); out.write(buffer,0,n);
                }
                out.getFD().sync();
            }
            StringBuilder hash=new StringBuilder();
            for(byte b:md.digest()) hash.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
            Quant matched=acceptsHash(preferred,hash.toString())?preferred:null;
            if(matched==null)for(Quant q:candidates)if(acceptsHash(q,hash.toString())){matched=q;break;}
            if(matched==null||total>matched.maxBytes)throw new IOException("SHA-256 não catalogado; "+total+" bytes; recebido "+hash+"; esperado para "+preferred.label+": "+preferred.sha);
            try(DataInputStream header=new DataInputStream(new FileInputStream(tmp))){if(header.readInt()!=0x47475546)throw new IOException("Cabeçalho GGUF inválido");}
            Files.move(tmp.toPath(),file(dir,matched).toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            return matched;
        } finally { if(tmp.exists()) tmp.delete(); }
    }
}
