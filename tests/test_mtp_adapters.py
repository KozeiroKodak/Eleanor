import sys
import unittest
from pathlib import Path
from unittest.mock import MagicMock
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
from mtp_github import GitHubStore
from mtp_postgres import PostgresStore

class AdapterTests(unittest.TestCase):
    def test_github_no_overwrite(self):
        store = GitHubStore("test")
        store.read = MagicMock(return_value="existing")
        store.request = MagicMock()
        store.create_if_absent("path", "new")
        store.request.assert_not_called()

    def test_github_create_without_sha(self):
        store = GitHubStore("test")
        store.read = MagicMock(return_value=None)
        store.request = MagicMock()
        store.create_if_absent("path", "new")
        self.assertNotIn("sha", store.request.call_args.args[2])

    def test_postgres_insert(self):
        conn = MagicMock()
        cursor = conn.cursor.return_value.__enter__.return_value
        payload = dict(entry_key="MTP-TEST", period="2026-12-04", title="test", category="validacao", content="{}", sources="hash")
        PostgresStore(conn).create_if_absent("MTP-TEST", payload)
        self.assertIn("ON CONFLICT (entry_key) DO NOTHING", cursor.execute.call_args.args[0])
        self.assertEqual(cursor.execute.call_args.args[1][0], "MTP-TEST")
        conn.commit.assert_called_once()

    def test_postgres_rollback(self):
        conn = MagicMock()
        conn.cursor.return_value.__enter__.return_value.execute.side_effect = RuntimeError()
        payload = dict(entry_key="MTP-TEST", period="", title="", category="", content="", sources="")
        with self.assertRaises(RuntimeError):
            PostgresStore(conn).create_if_absent("MTP-TEST", payload)
        conn.rollback.assert_called_once()
        conn.commit.assert_not_called()
