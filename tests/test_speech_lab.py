import unittest
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
P=ROOT/"android/app/src/main/java/io/github/kozeirokodak/eleanor"
ACTIVITY=(P/"SpeechLabActivity.java").read_text()
STORE=(P/"SpeechLabStore.java").read_text()
METRICS=(P/"SpeechMetrics.java").read_text()
LOCAL=(P/"LocalVoice.java").read_text()
MANIFEST=(ROOT/"android/app/src/main/AndroidManifest.xml").read_text()
class SpeechLabTests(unittest.TestCase):
    def test_existing_engines_and_consent(self):
        self.assertIn('<activity android:name=".SpeechLabActivity" android:exported="false"/>',MANIFEST)
        self.assertIn('engines=config.modelCatalog.speech()',ACTIVITY)
        self.assertIn('voice.listen(selected)',ACTIVITY)
        self.assertIn('selected.network()&&!networkApproved',ACTIVITY)
        self.assertIn('default void failed(SpeechFailure kind,String detail){state("idle",detail);}',LOCAL)
    def test_frozen_reference_and_terminal(self):
        self.assertIn('SpeechMetrics.compare(current.reference,heard)',ACTIVITY)
        self.assertIn('reference.setEnabled(false)',ACTIVITY)
        self.assertIn('next.setEnabled(false)',ACTIVITY)
        self.assertIn('!current.finish(outcome)',ACTIVITY)
        self.assertIn('SpeechLabTrial.Outcome.INTERRUPTED',ACTIVITY)
        self.assertIn('SpeechLabTrial.Outcome.CANCELLED',ACTIVITY)
        self.assertIn('SpeechLabTrial.Outcome.TIMEOUT',ACTIVITY)
    def test_private_transactional_migration(self):
        self.assertIn('SQLiteOpenHelper',STORE)
        self.assertIn('MAX_TRIALS=5000',STORE)
        self.assertIn('db.beginTransaction()',STORE)
        self.assertIn('legacy-v1',STORE)
        self.assertIn('success+noMatch+technical+timeout',STORE)
        self.assertIn('STORAGE.execute',ACTIVITY)
        for forbidden in ('FileOutputStream','AudioRecord','HttpURLConnection','SupabaseSession'):
            self.assertNotIn(forbidden,STORE)
        self.assertIn('nunca salva áudio',ACTIVITY)
