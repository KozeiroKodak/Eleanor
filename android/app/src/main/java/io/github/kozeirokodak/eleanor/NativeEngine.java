package io.github.kozeirokodak.eleanor;
final class NativeEngine {
    static { System.loadLibrary("eleanor"); }
    static native void reset();
    static native void cancel();
    static native byte[] run(byte[] path, byte[] prompt, int threads);
}
