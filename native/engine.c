// SPDX-License-Identifier: GPL-2.0-or-later
// Runs only on the dedicated VMU worker. All timings in nanoseconds.
#include <evmu/hw/evmu_device.h>
#include <stdint.h>
#include <string.h>
#include <stdlib.h>
#include <math.h>

#define SIZE 131072
static EvmuDevice *unit;
static double phase;

void vmu_end(void) {
    if (unit) EvmuDevice_unref(unit);
    unit = NULL;
}
int vmu_read(uint8_t *bin) {
    size_t count = SIZE;
    if (!unit) return 0;
    EvmuFlash_readBytes(unit->pFlash, 0, bin, &count);
    return count == SIZE;
}

int vmu_begin(const uint8_t *bin, const char *bios) {
    vmu_end();
    unit = EvmuDevice_create();
    if (!unit) return 0;
    size_t count = SIZE;
    EvmuFlash_writeBytes(unit->pFlash, 0, bin, &count);
    if (count != SIZE) goto fail;
    if (bios) {
        EvmuRom_loadBios(unit->pRom, bios);
        if (EvmuRom_biosType(unit->pRom) == EVMU_BIOS_TYPE_EMULATED ||
            EvmuRom_biosType(unit->pRom) == EVMU_BIOS_TYPE_UNKNOWN_IMAGE) goto fail;
    }
    EvmuIBehavior_reset(EVMU_IBEHAVIOR(unit));
    EvmuBuzzer_setEnabled(unit->pBuzzer, GBL_TRUE);
    phase = 0;
    return 1;
fail:
    vmu_end();
    return 0;
}

void vmu_step(int buttons, uint8_t *lcd, int16_t *audio) {
    if (!unit) return;
    EvmuGamepad *pad = unit->pGamepad;
    pad->up = !!(buttons&1); pad->down = !!(buttons&2);
    pad->left = !!(buttons&4); pad->right = !!(buttons&8);
    pad->a = !!(buttons&16); pad->b = !!(buttons&32);
    pad->mode = !!(buttons&64); pad->sleep = !!(buttons&128);
    // Keep the square wave continuous across iterations. 20 ms per frame at 24 kHz.
    for (unsigned part = 0; part < 4; ++part) {
        EvmuIBehavior_update(EVMU_IBEHAVIOR(unit), 5000000);
        const EvmuBuzzer *b = unit->pBuzzer;
        size_t samples = EvmuBuzzer_pcmSamples(b);
        const uint8_t *wave = EvmuBuzzer_pcmBuffer(b);
        double speed = EvmuBuzzer_pcmFrequency(b) / 24000.0;
        int audible = EvmuBuzzer_isActive(b) && samples && wave && speed > 0;
        for (int k = 0; k < 120; ++k) {
            if (audible && phase >= samples) phase = fmod(phase, samples);
            audio[part*120+k] = audible ? ((int)wave[(size_t)phase] - 191)*55 : 0;
            if (audible) phase += speed;
        }
    }
    for (size_t y=0;y<32;y++)
        for (size_t x=0;x<48;x++)
            lcd[y*48+x] = EvmuLcd_pixel(unit->pLcd,x,y) ? 1 : 0;
}
