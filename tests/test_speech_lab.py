import unittest
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
ACTIVITY=(ROOT/"android/app/src/main/java/io/github/kozeirokodak/eleanor/SpeechLabActivity.java").read_text()
STORE=(ROOT/"android/app/src/main/java/io/github/kozeirokodak/eleanor/SpeechLabStore.java").read_text()
METRICS=(ROOT/"android/app/src/main/java/io/github/kozeirokodak/eleanor/SpeechMetrics.java").read_text()
MANIFEST=(ROOT/"android/app/src/main/AndroidManifest.xml").read_text()

class SpeechLabTests(unittest.TestCase):
    def test_activity_is_private_and_reuses_existing_engines(self):
        self.assertIn('<activity android:name=".SpeechLabActivity" android:exported="false"/>',MANIFEST)
        self.assertIn('engines=config.modelCatalog.speech()',ACTIVITY)
        self.assertIn('voice.listen(selected)',ACTIVITY)
        self.assertIn('selected.network()&&!networkApproved',ACTIVITY)

    def test_metrics_are_human_referenced_and_bounded(self):
        self.assertIn('SpeechMetrics.compare(expected,transcript.text)',ACTIVITY)
        self.assertIn('wordErrors',METRICS)
        self.assertIn('characterErrors',METRICS)
        self.assertIn('MAX_TRIALS=100',STORE)
        self.assertIn('return p.edit().putString(KEY,next.toString()).commit()',STORE)

    def test_interrupted_activity_unlocks_controls(self):
        self.assertIn('busy=false;networkApproved=false;if(start!=null)unlock()',ACTIVITY)
        self.assertIn('histórico local não pôde ser salvo',ACTIVITY)

    def test_no_audio_is_persisted_or_uploaded(self):
        for forbidden in ('FileOutputStream','AudioRecord','HttpURLConnection','SupabaseSession'):
            self.assertNotIn(forbidden,STORE)
        self.assertIn('nunca salva áudio',ACTIVITY)

if __name__=='__main__': unittest.main()
