#include <jni.h>
#include <android/log.h>
#include <string>
#include "dobby.h"

#define LOG_TAG "MurderedNative"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

float vmOffsetX = 0.0f;
float vmOffsetY = 0.0f;
float vmOffsetZ = 0.0f;
bool fullbrightEnabled = false;

extern "C" JNIEXPORT void JNICALL
Java_dev_murdered_client_MainActivity_initNative(JNIEnv *env, jobject) {
    LOGI("Native lib loaded. Ready to hook.");
}

extern "C" JNIEXPORT void JNICALL
Java_dev_murdered_client_OverlayService_setViewModelOffset(JNIEnv *env, jobject, jfloat x, jfloat y, jfloat z) {
    vmOffsetX = x;
    vmOffsetY = y;
    vmOffsetZ = z;
    LOGI("VM Offset: %.2f, %.2f, %.2f", vmOffsetX, vmOffsetY, vmOffsetZ);
}

extern "C" JNIEXPORT void JNICALL
Java_dev_murdered_client_OverlayService_setFullbright(JNIEnv *env, jobject, jboolean enabled) {
    fullbrightEnabled = enabled;
    LOGI("Fullbright: %s", fullbrightEnabled ? "ON" : "OFF");
    // Хук на свет будет добавлен, когда узнаем смещение памяти под твою версию Бедрока
}