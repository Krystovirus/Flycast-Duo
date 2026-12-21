// SPDX-License-Identifier: GPL-2.0-or-later
#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
int vmu_begin(const uint8_t*,const char*);
int vmu_read(uint8_t*);
void vmu_step(int,uint8_t*,int16_t*);
void vmu_end(void);
#define CALL(n) Java_com_flycast_emulator_Duo_##n
JNIEXPORT jboolean JNICALL CALL(boot)(JNIEnv *e,jclass c,jbyteArray data,jstring firmware) {
    if(!data || (*e)->GetArrayLength(e,data)!=131072) return 0;
    jbyte *buf=(*e)->GetByteArrayElements(e,data,NULL);
    if(!buf) return 0;
    const char* path=firmware? (*e)->GetStringUTFChars(e,firmware,NULL) : NULL;
    int ok=(!firmware || path) && vmu_begin((uint8_t*)buf,path);
    if(path) (*e)->ReleaseStringUTFChars(e,firmware,path);
    (*e)->ReleaseByteArrayElements(e,data,buf,JNI_ABORT);
    return ok;
}
JNIEXPORT void JNICALL CALL(end)(JNIEnv *e,jclass c) { vmu_end(); }
JNIEXPORT void JNICALL CALL(step)(JNIEnv *e,jclass c,jint buttons,jbyteArray frame,jshortArray sound) {
    uint8_t lcd[1536]={0}; int16_t pcm[480]={0};
    vmu_step(buttons,lcd,pcm);
    (*e)->SetByteArrayRegion(e,frame,0,1536,(jbyte*)lcd);
    (*e)->SetShortArrayRegion(e,sound,0,480,pcm);
}
JNIEXPORT jbyteArray JNICALL CALL(dump)(JNIEnv *e,jclass c) {
    uint8_t *buf=malloc(131072);
    jbyteArray arr=NULL;
    if(buf && vmu_read(buf)) {
        arr=(*e)->NewByteArray(e,131072);
        if(arr) (*e)->SetByteArrayRegion(e,arr,0,131072,(jbyte*)buf);
    }
    free(buf);
    return arr;
}
