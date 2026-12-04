"""Static safety gates for the inactive OTA Express persistence foundation."""
import unittest
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
JAVA=ROOT/"android/app/src/main/java/io/github/kozeirokodak/eleanor"

class OtaExpressProtectionTests(unittest.TestCase):
    def test_guard_precedes_database_open(self):
        main=(JAVA/"MainActivity.java").read_text()
        self.assertLess(main.index("PersistenceGuard.prepare"),main.index("new KnowledgeStore"))
        knowledge=(JAVA/"KnowledgeActivity.java").read_text()
        self.assertLess(knowledge.index("PersistenceGuard.prepare"),knowledge.index("new KnowledgeStore"))

    def test_snapshot_is_private_bounded_and_verified(self):
        guard=(JAVA/"PersistenceGuard.java").read_text()
        for required in ["getNoBackupFilesDir", "AtomicFile", "MAX_TOTAL", "MAX_SNAPSHOTS", "integrity_check(1)", "wal_checkpoint(TRUNCATE)", "sha256", "getDatabasePath", "shared_prefs", '"preferences/"']:
            self.assertIn(required,guard)
        self.assertLess(guard.index("renameTo(complete)"),guard.index("writeMarker(marker,id,sourceCore)",guard.index("renameTo(complete)")))
        self.assertNotIn("PluginSecrets.load",guard)
        self.assertIn('!"plugins.xml".equals',guard)
        self.assertNotIn("getExternal",guard)

    def test_deleted_learning_cannot_be_reintroduced(self):
        knowledge=(JAVA/"KnowledgeStore.java").read_text()
        self.assertIn("sync_tombstones",knowledge)
        self.assertIn("claimTombstone",knowledge)
        self.assertIn("if(blocked(db,id,a.claim))return false",knowledge)

    def test_channels_are_inactive_and_monotonic(self):
        ledger=(JAVA/"OtaExpressLedger.java").read_text()
        store=(JAVA/"OtaExpressStateStore.java").read_text()
        self.assertIn('PREVIEW="preview",OFFICIAL="official"',ledger)
        self.assertIn("candidate.sequence<=globalSequence",ledger)
        self.assertIn("preview.apkSha",ledger)
        self.assertIn("AtomicFile",store)
        for forbidden in ["HttpURLConnection", "DownloadManager", "startActivity", "PackageInstaller"]:
            self.assertNotIn(forbidden,ledger+store)

    def test_legacy_ota_contract_remains_unchanged(self):
        manifest=(JAVA/"OtaManifest.java").read_text()
        self.assertIn('"alpha".equals(m.getString("channel"))',manifest)
        self.assertIn('m.getInt("schema_version")==1',manifest)

if __name__=="__main__":unittest.main()
