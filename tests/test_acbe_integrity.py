"""Exercise the actual Java SQLite schema and retrieval SQL, without an Android emulator."""
import json,re,sqlite3,unittest
from pathlib import Path
P=Path(__file__).resolve().parents[1]/"android/app/src/main/java/io/github/kozeirokodak/eleanor"
CODE=(P/"KnowledgeStore.java").read_text()
ACT=(P/"KnowledgeActivity.java").read_text()
class AcbeIntegrityTests(unittest.TestCase):
    def setUp(self):
        self.db=sqlite3.connect(":memory:")
        self.db.execute("PRAGMA foreign_keys=ON")
        schema=CODE.split("static String[] schema()",1)[1].split("};}",1)[0]
        for raw in re.findall(r'"(?:CREATE TABLE|CREATE INDEX)(?:[^"\\]|\\.)*"',schema):
            self.db.execute(json.loads(raw))
        self.lookup=re.search(r'"(SELECT id,subject,claim,scope,language,origin,status,model,created_at,updated_at,valid_until,use_count FROM knowledge_items WHERE subject=[^"]+)"',CODE).group(1)
        self.db.execute("INSERT INTO knowledge_items(id,subject,claim,scope,language,version,origin,status,created_at,updated_at,valid_until) VALUES (?,?,?,?,?,?,?,?,?,?,?)",("a","Como usar SDK Kotlin?","Trecho oficial","source_quote","pt-BR","official-doc-extract-v2","verified_research","supported",100,100,200))
    def tearDown(self):self.db.close()
    def get(self,q="Como usar SDK Kotlin?",lang="pt-BR",policy="official-doc-extract-v2",now=150):
        return self.db.execute(self.lookup,(q,lang,policy,str(now),str(now))).fetchall()
    def test_exact_scope_locale_expiration(self):
        self.assertEqual(len(self.get()),1)
        for args in [("Como usar SDK Java?",),("Como usar SDK Kotlin?","en-US"),("Como usar SDK Kotlin?","pt-BR","old"),("Como usar SDK Kotlin?","pt-BR","official-doc-extract-v2",200),("Como usar SDK Kotlin?","pt-BR","official-doc-extract-v2",99)]:
            self.assertEqual(self.get(*args),[])
        self.db.execute("UPDATE knowledge_items SET scope='general'");self.assertEqual(self.get(),[])
    def test_quarantine_migration_and_delete_cascade(self):
        sql=re.search(r'db.execSQL\("(UPDATE knowledge_items SET status=[^"]+)"\)',CODE).group(1)
        self.db.execute(sql);self.assertEqual(self.get(),[])
        self.db.execute("INSERT INTO evidence VALUES (?,?,?,?,?,?,?,?)",("e","a","https://supabase.com/docs/reference/kotlin/x","doc","quote","official_direct_quote",100,"hash"))
        self.db.execute("DELETE FROM knowledge_items WHERE id='a'")
        self.assertEqual(self.db.execute("SELECT count(*) FROM evidence").fetchone()[0],0)
    def test_integrity_check_sql_from_java(self):
        m=re.search(r'rawQuery\("(PRAGMA integrity_check)"',CODE)
        self.assertIsNotNone(m,"KnowledgeStore.integrity usa PRAGMA integrity_check (missão OC-01 seção 4)")
        self.assertEqual(self.db.execute(m.group(1)).fetchone()[0],"ok")
    def test_activity_surfaces_integrity(self):
        self.assertIn('" | Integridade: "+store.integrity()',ACT)
