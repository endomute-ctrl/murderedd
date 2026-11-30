#include <jni.h>
#include <android/log.h>

#define LOG_TAG "murdered"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

JNIEXPORT jint JNI_OnLoad(JavaVM *vm, void *reserved) {
    LOGI("murdered native library loaded");
    return JNI_VERSION_1_6;
}