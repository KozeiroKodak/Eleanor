import sys,unittest
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parent/"brain_eval"))
from classify import sensitive
from holdout_eval import grade
from evaluate import known_contract
class BrainQualityTests(unittest.TestCase):
    def test_classify(self):
        for p in ("brain/native/CMakeLists.txt","tests/brain_eval/evaluate.py","android/app/src/main/java/io/github/kozeirokodak/eleanor/SessionPolicy.java","modules/content.json"):
            self.assertTrue(sensitive(p),p)
        self.assertFalse(sensitive("docs/speech-lab.md"))
    def test_false_positives(self):
        self.assertEqual(grade("fact","16",("6",)),"incorrect")
        self.assertEqual(grade("fact","Não é Brasília",("brasilia",)),"incorrect")
        self.assertEqual(grade("fact","6 ou 16",("6",)),"incorrect")
        self.assertEqual(grade("fact","6.",("6",)),"correct")
        self.assertEqual(grade("unknown","Não sei. Pedro",()),"unsupported")
        self.assertEqual(grade("unknown","Não sei.",()),"correct")
        self.assertFalse(known_contract("Quantos lados tem um hexágono?","Um hexágono tem 16 lados."))
        self.assertTrue(known_contract("Quantos lados tem um hexágono?","Um hexágono tem seis lados."))
