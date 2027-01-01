#include <jni.h>
#include <string>

extern "C"
JNIEXPORT jstring JNICALL
Java_com_sirius_Sirius_nativeVersion(JNIEnv* env, jclass) {
    const std::string version = "Native Core 0.1.0";
    return env->NewStringUTF(version.c_str());
}
