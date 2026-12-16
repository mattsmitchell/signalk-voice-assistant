#include <jni.h>
#include "whisper.h"
#include <vector>
#include <algorithm>
#include <string>

extern "C" JNIEXPORT jlong JNICALL
Java_org_signalk_voice_Whisper_open(JNIEnv *e, jclass, jstring file) {
    const char *path = e->GetStringUTFChars(file, nullptr);
    auto cfg = whisper_context_default_params();
    cfg.use_gpu = false;
    auto ctx = whisper_init_from_file_with_params(path, cfg);
    e->ReleaseStringUTFChars(file, path);
    return reinterpret_cast<jlong>(ctx);
}
extern "C" JNIEXPORT void JNICALL
Java_org_signalk_voice_Whisper_free(JNIEnv *, jclass, jlong handle) {
    whisper_free(reinterpret_cast<whisper_context *>(handle));
}
extern "C" JNIEXPORT jbyteArray JNICALL
Java_org_signalk_voice_Whisper_decode(JNIEnv *e, jclass, jlong handle, jshortArray input, jboolean short_context) {
    auto ctx = reinterpret_cast<whisper_context *>(handle);
    int n = e->GetArrayLength(input);
    std::vector<float> pcm(n);
    auto raw = e->GetShortArrayElements(input, nullptr);
    for (int i=0; i<n; ++i) pcm[i]=raw[i]/32768.f;
    e->ReleaseShortArrayElements(input,raw,JNI_ABORT);
    auto p = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    p.n_threads=4;
    // Whisper's audio encoder uses 50 positions per second.
    // Leave extra context beyond the complete clip, including its quiet tail.
    if (short_context) {
        const int positions = (n + 319) / 320 + 64;
        p.audio_ctx = std::min(whisper_n_audio_ctx(ctx),
            std::max(256, ((positions + 63) / 64) * 64));
    }
    p.language="en";
    p.no_context=true;
    p.no_timestamps=true;
    p.print_progress=p.print_realtime=p.print_timestamps=false;
    p.temperature_inc=0;
    p.suppress_nst=true;
    if (whisper_full(ctx,p,pcm.data(),n)!=0) return nullptr;
    std::string text;
    for(int i=0;i<whisper_full_n_segments(ctx);++i)
        text+=whisper_full_get_segment_text(ctx,i);
    auto result=e->NewByteArray(text.size());
    e->SetByteArrayRegion(result,0,text.size(),reinterpret_cast<const jbyte*>(text.data()));
    return result;
}
