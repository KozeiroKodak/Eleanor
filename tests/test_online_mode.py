"""Execute the production OFF boundary on a host JVM; no Android or provider credentials."""
import shutil
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
class OnlineModeTests(unittest.TestCase):
    def test_runtime_selection_and_fallback(self):
        self.assertIsNotNone(shutil.which('javac'), 'JDK required for routing gate')
        source=ROOT/'android/app/src/main/java/io/github/kozeirokodak/eleanor/OnlineMode.java'
        harness='''package io.github.kozeirokodak.eleanor;
import java.util.concurrent.atomic.AtomicBoolean;
public class OnlineHarness {
 public static void main(String[] args){
  if(OnlineMode.attempt(()->false,()->{throw new AssertionError("OFF probed network");},()->false,()->{throw new AssertionError("OFF remote");})!=null)throw new AssertionError();
  if(!"online".equals(OnlineMode.attempt(()->true,()->true,()->false,()->"online")))throw new AssertionError();
  for(boolean ready:new boolean[]{false,true}){
   String remote=OnlineMode.attempt(()->true,()->ready,()->false,()->{throw new java.io.IOException("unavailable");});
   String selected=remote==null?"local":remote;
   if(!"local".equals(selected))throw new AssertionError();
  }
  AtomicBoolean on=new AtomicBoolean(true);
  if(OnlineMode.attempt(on::get,()->true,()->false,()->{on.set(false);return "stale";})!=null)throw new AssertionError();
 }
}'''
        with tempfile.TemporaryDirectory() as tmp:
            test=Path(tmp)/'OnlineHarness.java';test.write_text(harness,encoding='utf8')
            subprocess.run(['javac','-encoding','UTF-8','-d',tmp,str(source),str(test)],check=True,capture_output=True)
            subprocess.run(['java','-cp',tmp,'io.github.kozeirokodak.eleanor.OnlineHarness'],check=True,capture_output=True)

    def test_off_guards_existing_network_paths(self):
        base=ROOT/'android/app/src/main/java/io/github/kozeirokodak/eleanor'
        research=(base/'OnlineResearch.java').read_text(encoding='utf8')
        self.assertIn('return OnlineEngine.enabled(p)&&p.getBoolean("online",false)',research)
        voice=(base/'LocalVoice.java').read_text(encoding='utf8')
        self.assertIn('choice.network()&&!OnlineEngine.enabled(OnlineResearch.prefs(context))',voice)
        main=(base/'MainActivity.java').read_text(encoding='utf8')
        self.assertIn('OnlineEngine.enabled(OnlineResearch.prefs(MainActivity.this))&&!autoOtaInFlight',main)
        self.assertIn('inferMessage(question,spoken,true)',main)
