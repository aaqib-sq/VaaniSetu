// JNI pul: Kotlin TinyAsrNative <-> tinyasr C API (Apache-2.0, dkaraush/tinyasr).
#include <jni.h>
#include <string>
#include "tinyasr.h"

static std::string g_last_error;

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_aaqib_vaanisetu_voice_TinyAsrNative_loadModel(
        JNIEnv *env, jobject /*thiz*/, jstring asr_path, jstring vad_path) {
    const char *asr = env->GetStringUTFChars(asr_path, nullptr);
    const char *vad = env->GetStringUTFChars(vad_path, nullptr);
    char err[512] = {0};
    tinyasr_models *m = tinyasr_load_file(asr, vad, err, sizeof err);
    if (m == nullptr) g_last_error = err;
    env->ReleaseStringUTFChars(asr_path, asr);
    env->ReleaseStringUTFChars(vad_path, vad);
    if (m != nullptr) tinyasr_set_threads(m, 2);
    return reinterpret_cast<jlong>(m);
}

JNIEXPORT jstring JNICALL
Java_com_aaqib_vaanisetu_voice_TinyAsrNative_lastError(JNIEnv *env, jobject /*thiz*/) {
    return env->NewStringUTF(g_last_error.c_str());
}

JNIEXPORT jlong JNICALL
Java_com_aaqib_vaanisetu_voice_TinyAsrNative_sessionNew(
        JNIEnv *env, jobject /*thiz*/, jlong models, jstring lang) {
    const char *l = env->GetStringUTFChars(lang, nullptr);
    char err[512] = {0};
    tinyasr_session *s = tinyasr_session_new(
            reinterpret_cast<tinyasr_models *>(models), l, nullptr, 0, 0, err, sizeof err);
    if (s == nullptr) g_last_error = err;
    env->ReleaseStringUTFChars(lang, l);
    return reinterpret_cast<jlong>(s);
}

JNIEXPORT jstring JNICALL
Java_com_aaqib_vaanisetu_voice_TinyAsrNative_sessionPush(
        JNIEnv *env, jobject /*thiz*/, jlong session, jfloatArray pcm) {
    jsize n = env->GetArrayLength(pcm);
    jfloat *buf = env->GetFloatArrayElements(pcm, nullptr);
    const char *json = tinyasr_session_push(
            reinterpret_cast<tinyasr_session *>(session), buf, static_cast<size_t>(n));
    std::string out = json != nullptr ? json : "[]";
    env->ReleaseFloatArrayElements(pcm, buf, JNI_ABORT);
    return env->NewStringUTF(out.c_str());
}

JNIEXPORT jstring JNICALL
Java_com_aaqib_vaanisetu_voice_TinyAsrNative_sessionFinish(
        JNIEnv *env, jobject /*thiz*/, jlong session) {
    const char *json = tinyasr_session_finish(reinterpret_cast<tinyasr_session *>(session));
    return env->NewStringUTF(json != nullptr ? json : "[]");
}

JNIEXPORT void JNICALL
Java_com_aaqib_vaanisetu_voice_TinyAsrNative_sessionFree(
        JNIEnv * /*env*/, jobject /*thiz*/, jlong session) {
    tinyasr_session_free(reinterpret_cast<tinyasr_session *>(session));
}

JNIEXPORT void JNICALL
Java_com_aaqib_vaanisetu_voice_TinyAsrNative_freeModel(
        JNIEnv * /*env*/, jobject /*thiz*/, jlong models) {
    tinyasr_free(reinterpret_cast<tinyasr_models *>(models));
}

}  // extern "C"
