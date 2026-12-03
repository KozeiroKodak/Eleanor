package io.github.kozeirokodak.eleanor;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.nio.file.Files;
public class ModelsTest {
    @Test public void trustedAlternateOnly(){
        String hash="b1baabd6b729e4041822220d3e648e00d99cac5df86b10dffb77bcccf0688e39";
        assertTrue(Models.acceptsHash(Models.Quant.Q4_K_M,hash));
        assertFalse(Models.acceptsHash(Models.Quant.Q8_0,hash));
        assertFalse(Models.acceptsHash(Models.Quant.Q4_K_M,"a".repeat(64)));
    }
    @Test public void independentPaths() {
        File dir=new File("models");
        assertEquals(new File(dir,"Q4_K_M.gguf"),Models.file(dir,Models.Quant.Q4_K_M));
        assertEquals(new File(dir,"Q8_0.gguf"),Models.file(dir,Models.Quant.Q8_0));
        assertNotEquals(Models.file(dir,Models.Quant.Q4_K_M),Models.file(dir,Models.Quant.QWEN_CODER_Q4_K_M));
        assertTrue(Models.Quant.QWEN_CODER_Q4_K_M.maxBytes>1000000000L);
    }
    @Test public void wrongHashNeverOverwrites() throws Exception {
        File dir=Files.createTempDirectory("qwen-import").toFile();
        File original=Models.file(dir,Models.Quant.QWEN_CODER_Q4_K_M);
        try {
            Files.write(original.toPath(),new byte[]{1,2,3});
            try{Models.install(new ByteArrayInputStream(new byte[]{9,8,7}),dir,Models.Quant.QWEN_CODER_Q4_K_M);fail("Invalid hash accepted");}
            catch(IOException expected){assertTrue(expected.getMessage().contains("SHA-256")||expected.getMessage().contains("Espaço insuficiente"));}
            assertArrayEquals(new byte[]{1,2,3},Files.readAllBytes(original.toPath()));
            assertEquals(1,dir.listFiles().length);
        }finally{for(File file:dir.listFiles())file.delete();dir.delete();}
    }
}
