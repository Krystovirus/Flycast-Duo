// SPDX-License-Identifier: GPL-2.0-or-later
package com.flycast.emulator;

final class LcdLayout {
    // The handheld's LCD faces the other way when inserted into a controller.
    // Flags are applied only to the 48x32 pixels, never to the touch controls.
    static int defaultFlip(boolean standalone){return standalone?0:3;}
    static int source(int index,int flip){
        int x=index%48,y=index/48;
        return ((flip&2)!=0?31-y:y)*48+((flip&1)!=0?47-x:x);
    }
    static float pitch(int w,int h,int scale){
        float s=Math.min(w/50f,h/34f);
        return (scale==0&&s>=1)?(float)Math.floor(s):s;
    }
}
