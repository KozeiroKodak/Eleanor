package io.github.kozeirokodak.eleanor;
import java.io.*;
import java.nio.file.*;
import java.security.*;
final class Models {
    enum Quant {
        Q4_K_M("c866c9f113f2e9aa2225c5997ede437392b8fa844ba5db9e4c77e315ffe20800"),
        Q8_0("2fd6d1f8cf6b0b09a24c3b85af5c76cced2de37de8436fab96a6126a8a52a703");
        final String sha;
        Quant(String sha) { this.sha=sha; }
    }
    static File file(File dir, Quant quant) { return new File(dir,quant.name()+".gguf"); }
    static void install(InputStream in, File dir, Quant q) throws Exception {
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Pasta indisponivel");
        File tmp=File.createTempFile("model-", ".part",dir);
        try {
            MessageDigest md=MessageDigest.getInstance("SHA-256");
            long total=0;
            try (FileOutputStream out=new FileOutputStream(tmp)) {
                byte[] buffer=new byte[65536]; int n;
                while ((n=in.read(buffer))!=-1) {
                    if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Importacao cancelada");
                    total+=n;
                    if (total>350000000L) throw new IOException("Arquivo maior que o permitido");
                    md.update(buffer,0,n); out.write(buffer,0,n);
                }
                out.getFD().sync();
            }
            StringBuilder hash=new StringBuilder();
            for(byte b:md.digest()) hash.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
            if (!q.sha.equals(hash.toString())) throw new IOException("SHA-256 incorreto para "+q.name());
            Files.move(tmp.toPath(),file(dir,q).toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally { if(tmp.exists()) tmp.delete(); }
    }
}
