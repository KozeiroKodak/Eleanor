import unittest

class Core41TransportHold(unittest.TestCase):
    def test_do_not_publish_transport_commit(self):
        self.fail("Commit de transporte do core41; aplicar o pack antes de abrir PR.")
