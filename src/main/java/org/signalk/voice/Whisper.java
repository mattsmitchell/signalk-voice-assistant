package org.signalk.voice;

import java.util.Arrays;
import java.nio.charset.StandardCharsets;

final class Whisper implements AutoCloseable {
    static { System.loadLibrary("boaty"); }
    private static native long open(String file);
    private static native byte[] decode(long handle, short[] pcm, boolean shortContext);
    private static native void free(long handle);
    private final long handle;
    Whisper(String path) {
        handle=open(path);
        if(handle==0) throw new IllegalStateException("Cannot open Whisper model");
    }
    String transcribe(short[] samples, boolean shortContext) {
        byte[] bytes=decode(handle,samples,shortContext);
        if(bytes==null) throw new IllegalStateException("Whisper decode failed");
        return new String(bytes,StandardCharsets.UTF_8).trim();
    }
    public void close() { free(handle); }
}
