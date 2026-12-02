package io.github.kozeirokodak.eleanor;
import java.io.*;
import java.nio.file.*;
import java.security.*;
final class Models {
    enum Quant {
        Q4_K_M("c866c9f113f2e9aa2225c5997ede437392b8fa844ba5db9e4c77e315ffe20800","Gemma 270M Q4_K_M",350000000L),
        Q8_0("2fd6d1f8cf6b0b09a24c3b85af5c76cced2de37de8436fab96a6126a8a52a703","Gemma 270M Q8_0",350000000L),
        QWEN_CODER_Q4_K_M("cc324af070c2ecbfd324a30884d2f951a7ff756aba85cb811a6ec436933bb046","Qwen2.5-Coder 1.5B Q4_K_M",1200000000L);
        final String sha,label; final long maxBytes;
        Quant(String sha,String label,long maxBytes) { this.sha=sha;this.label=label;this.maxBytes=maxBytes; }
        boolean qwen(){return this==QWEN_CODER_Q4_K_M;}
    }
    static File file(File dir, Quant quant) { return new File(dir,quant.name()+".gguf"); }
    static void install(InputStream in, File dir, Quant q) throws Exception {
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Pasta indisponivel");
        if(dir.getUsableSpace()<q.maxBytes+32L*1048576)throw new IOException("Espaço insuficiente para importar "+q.label);
        File tmp=File.createTempFile("model-", ".part",dir);
        try {
            MessageDigest md=MessageDigest.getInstance("SHA-256");
            long total=0;
            try (FileOutputStream out=new FileOutputStream(tmp)) {
                byte[] buffer=new byte[65536]; int n;
                while ((n=in.read(buffer))!=-1) {
                    if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Importacao cancelada");
                    total+=n;
                    if (total>q.maxBytes) throw new IOException("Arquivo maior que o permitido");
                    md.update(buffer,0,n); out.write(buffer,0,n);
                }
                out.getFD().sync();
            }
            StringBuilder hash=new StringBuilder();
            for(byte b:md.digest()) hash.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
            if (!q.sha.equals(hash.toString())) throw new IOException("SHA-256 incorreto para "+q.label);
            Files.move(tmp.toPath(),file(dir,q).toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally { if(tmp.exists()) tmp.delete(); }
    }
}
