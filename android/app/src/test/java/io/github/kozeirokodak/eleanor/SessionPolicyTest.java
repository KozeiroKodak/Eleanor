package io.github.kozeirokodak.eleanor;
import java.io.File;
import java.nio.file.Files;
import org.junit.Test;
import static org.junit.Assert.*;
public class SessionPolicyTest{
 @Test public void resourceGuards(){
   assertTrue(SessionPolicy.retain("adaptive",2500,false,0,false,1200));
   assertFalse(SessionPolicy.retain("economy",9999,false,0,false,1200));
   assertFalse(SessionPolicy.retain("continuous",9999,false,2,false,1200));
   assertFalse(SessionPolicy.retain("adaptive",1100,false,0,false,1200));
   assertEquals(1,SessionPolicy.slots("adaptive",7377,2500,false,0,false,1200,1000,false));
   assertEquals(2,SessionPolicy.slots("continuous",7377,4200,false,0,false,1200,1000,false));
   assertEquals(1,SessionPolicy.slots("continuous",7377,4200,false,3,false,1200,1000,false));
   assertEquals(2100,SessionPolicy.effectiveAvailable(1300,800,1200,false,0));
   assertEquals(900,SessionPolicy.effectiveAvailable(900,800,1200,false,0));
   assertTrue(SessionPolicy.compactResearch("Qual o placar do jogo do Grêmio?"));
   assertFalse(SessionPolicy.compactResearch("Compare o código Python"));
 }
 @Test public void selectsOnlyImportedAndAdmitted()throws Exception{
   File dir=Files.createTempDirectory("routing").toFile();
   try{
     Models.Quant a=Models.Quant.Q4_K_M,b=Models.Quant.QWEN_CODER_Q4_K_M;
     Models.file(dir,a).createNewFile();Models.file(dir,b).createNewFile();
     assertEquals(a,SessionPolicy.choose(Models.Quant.values(),b,dir,"Bom dia",true,m->true));
     assertEquals(b,SessionPolicy.choose(Models.Quant.values(),a,dir,"Analise o código Python",true,m->true));
     assertEquals(a,SessionPolicy.choose(Models.Quant.values(),b,dir,"Analise o código Python",true,m->m!=b));
   }finally{for(File file:dir.listFiles())file.delete();dir.delete();}
 }
}
