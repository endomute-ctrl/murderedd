#include <jni.h>
#include <android/log.h>
#include <string>

#define LOG_TAG "MurderedNative"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

// Глобальные переменные для смещения view model
float vmOffsetX = 0.0f;
float vmOffsetY = 0.0f;
float vmOffsetZ = 0.0f;

extern "C" JNIEXPORT void JNICALL
Java_dev_murdered_client_MainActivity_initNative(JNIEnv *env, jobject /* this */) {
    LOGI("Native library loaded successfully. Waiting for hooks.");
    // Здесь в будущем будет инициализация Dobby/ShadowHook
}

extern "C" JNIEXPORT void JNICALL
Java_dev_murdered_client_OverlayService_setViewModelOffset(JNIEnv *env, jobject /* this */,
                                                           jfloat x, jfloat y, jfloat z) {
    vmOffsetX = x;
    vmOffsetY = y;
    vmOffsetZ = z;
    LOGI("ViewModel offset updated: X=%.2f, Y=%.2f, Z=%.2f", vmOffsetX, vmOffsetY, vmOffsetZ);
}