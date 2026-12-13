import importlib.util, pathlib, unittest
spec=importlib.util.spec_from_file_location("pim",pathlib.Path(__file__).resolve().parents[1]/"scripts/pim.py")
pim=importlib.util.module_from_spec(spec);spec.loader.exec_module(pim)
class PimTest(unittest.TestCase):
    def test_json(self):
        pim.inspect("modules/content.json",None,b'{"revision":27}')
        with self.assertRaises(ValueError): pim.inspect("modules/content.json",None,b'$(cat /tmp/file)')
    def test_literal_shell_substitution_cpp(self):
        with self.assertRaises(ValueError): pim.inspect("brain/native/engine.cpp",b"x"*10000,b"$(cat /tmp/engine_patched.cpp)")
    def test_truncation(self):
        with self.assertRaises(ValueError): pim.inspect("A.java",b"x"*10000,b"x"*1000)
    def test_deletion(self):
        with self.assertRaises(ValueError): pim.inspect("modules/content.json",b"{}",None)
    def test_normal(self):
        pim.inspect("A.java",b"x"*10000,b"x"*9500)
