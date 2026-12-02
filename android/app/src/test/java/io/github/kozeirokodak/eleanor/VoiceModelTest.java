package io.github.kozeirokodak.eleanor;
import java.io.*;
import java.nio.file.Files;
import java.util.zip.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class VoiceModelTest {
    private byte[] zip(String... names)throws Exception{
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        try(ZipOutputStream z=new ZipOutputStream(b)){for(String n:names){z.putNextEntry(new ZipEntry("vosk-model-small-pt-0.3/"+n));z.write(1);z.closeEntry();}}
        return b.toByteArray();
    }
    @Test public void validAndInvalidReplacement()throws Exception{
        File d=Files.createTempDirectory("voice-test").toFile();
        try{
            VoiceModel.install(new ByteArrayInputStream(zip("final.mdl","mfcc.conf","HCLr.fst","Gr.fst","disambig_tid.int")),d);
            assertTrue(VoiceModel.ready(d));
            try{VoiceModel.install(new ByteArrayInputStream(zip("../escape")),d);fail();}catch(IOException expected){}
            assertTrue(VoiceModel.ready(d));assertFalse(new File(d,"escape").exists());
        }finally{VoiceModel.delete(d);}
    }
    @Test public void incompleteRejected()throws Exception{
        File d=Files.createTempDirectory("voice-test").toFile();
        try{try{VoiceModel.install(new ByteArrayInputStream(zip("am/final.mdl")),d);fail();}catch(IOException expected){}assertFalse(VoiceModel.ready(d));}finally{VoiceModel.delete(d);}
    }
}
