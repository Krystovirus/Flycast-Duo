// SPDX-License-Identifier: GPL-2.0-or-later
#include <stdint.h>
#include <stdio.h>
#include <string.h>
#include <stdlib.h>
#include <evmu/hw/evmu_device.h>
int vmu_begin(const uint8_t*,const char*);
int vmu_read(uint8_t*);
void vmu_step(int,uint8_t*,int16_t*);
void vmu_end(void);
static uint8_t card[131072], copy[131072], frame[1536];
static int16_t pcm[480];
int main(void) {
    EvmuDevice* initial = EvmuDevice_create();
    if (!initial) return 1;
    size_t len=sizeof card;
    EvmuFlash_readBytes(initial->pFlash,0,card,&len);
    EvmuDevice_unref(initial);
    // Original LC8670 smoke program. Turn on the LCD, set a test pixel
    // pattern and continuously mirror port 3 to the second screen byte.
    const uint8_t probe[] = {
        0x23,0x08,0, 0x23,0x25,0, 0x23,0x27,0x80,
        0x23,0x80,0xa5, 0x23,0x4c,0xff,
        0x03,0x4c,0x13,0x81,0x01,0xfa
    };
    memcpy(card,probe,sizeof probe);
    for (int n=0;n<2;n++) {
        if (!vmu_begin(card,NULL)) return 2;
        vmu_step(0,frame,pcm);
        int a=0, b=0;
        for(int i=0;i<8;i++){ a=2*a+frame[i]; b=2*b+frame[8+i]; }
        vmu_step(16,frame,pcm);
        int c=0;
        for(int i=0;i<8;i++) c=2*c+frame[8+i];
        printf("CPU, LCD and A: pattern=%02x port=%02x -> %02x\n",a,b,c);
        if (a!=0xa5 || b==c) return 3;
        if(!vmu_read(copy) || memcmp(copy,card,sizeof card)) return 4;
        vmu_end();
    }
    puts("PASS: LC8670 code, LCD pixels, input, 128 KiB flash roundtrip, restart");
    return 0;
}
