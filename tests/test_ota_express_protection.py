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

    def test_channels_are_separate_and_public_bridge_is_inactive(self):
        ledger=(JAVA/"OtaExpressLedger.java").read_text()
        store=(JAVA/"OtaExpressStateStore.java").read_text()
        self.assertIn('PREVIEW="preview",OFFICIAL="official"',ledger)
        self.assertIn("candidate.sequence<existing.sequence",ledger)
        self.assertIn("stageOfficial",ledger)
        self.assertIn("high_water",ledger)
        self.assertIn("TRANSITION_BRIDGE=false",store)
        self.assertIn("selected_channel",store)
        self.assertIn("MAX_HISTORY",store)
        self.assertIn("AtomicFile",store)
        for forbidden in ["HttpURLConnection", "DownloadManager", "startActivity", "PackageInstaller"]:
            self.assertNotIn(forbidden,ledger+store)

    def test_express_identity_is_signed_and_legacy_remains_active(self):
        express=(JAVA/"OtaExpressManifest.java").read_text();updater=(JAVA/"OtaUpdater.java").read_text()
        for required in ["SHA256withRSA","dependencies_sha256","core_schema","runtime_schema","modules_revision","expires_at_epoch"]:self.assertIn(required,express)
        self.assertIn("effectiveChannel",updater)

    def test_modular_contract_is_declarative_and_does_not_bump_apk(self):
        contract=(JAVA/"ModuleContract.java").read_text();envelope=(JAVA/"ModuleEnvelope.java").read_text();gradle=(ROOT/"android/app/build.gradle").read_text()
        for required in ["sha256","depends","requireFresh","rejectCycles"]:self.assertIn(required,contract)
        self.assertIn("verifyStored",envelope)
        import json
        project=json.loads((ROOT/"config/project.json").read_text())
        self.assertIn(f"versionCode {project['core_version']}",gradle)
        self.assertIn(f"versionName '{project['version_name']}'",gradle)

    def test_legacy_ota_contract_remains_unchanged(self):
        manifest=(JAVA/"OtaManifest.java").read_text()
        self.assertIn('"alpha".equals(m.getString("channel"))',manifest)
        self.assertIn('m.getInt("schema_version")==1',manifest)

if __name__=="__main__":unittest.main()
