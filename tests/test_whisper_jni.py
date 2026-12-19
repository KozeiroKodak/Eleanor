import unittest
from pathlib import Path

BRIDGE = Path(__file__).resolve().parents[1] / "brain" / "whisper" / "bridge.cpp"


class WhisperJniContract(unittest.TestCase):
    def test_cancellation_lookup_releases_local_ref_and_clears_pending(self):
        text = BRIDGE.read_text()
        self.assertIn('if(!clazz)throw std::runtime_error("Cancellation unavailable");', text)
        self.assertIn(
            'if(!get){if(env->ExceptionCheck())env->ExceptionClear();env->DeleteLocalRef(clazz);throw std::runtime_error("Cancellation unavailable");}',
            text,
        )
        self.assertIn("env->DeleteLocalRef(clazz);", text)
        self.assertNotIn('jclass clazz=env->GetObjectClass(flag);jmethodID get=', text)

    def test_catch_does_not_throw_from_a_null_class(self):
        text = BRIDGE.read_text()
        self.assertNotIn('env->ThrowNew(env->FindClass("java/lang/IllegalStateException"),e.what())', text)
        self.assertIn(
            'jclass ise=env->FindClass("java/lang/IllegalStateException");if(ise){env->ThrowNew(ise,e.what());env->DeleteLocalRef(ise);}',
            text,
        )


if __name__ == "__main__":
    unittest.main()
