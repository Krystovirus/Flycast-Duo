// SPDX-License-Identifier: GPL-2.0-or-later
package com.flycast.emulator;
import android.content.Context;
import android.graphics.*;
import android.view.View;

final class Matrix extends View {
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF rect=new RectF();
    static final int[][] palettes={{0xffc6d6ad,0xff253631},{0xffb5e5fc,0xff142e55},{0xffffd6a1,0xff4b2824},{0xff252c34,0xffdbf8e9}};
    String message="";
    byte[] pixels;
    int palette;
    Matrix(Context c){super(c);setContentDescription("VMU LCD 48 × 32");}
    void show(byte[] image,String wait){pixels=image;message=wait;invalidate();}
    @Override protected void onDraw(Canvas c) {
        int w=getWidth(),h=getHeight();
        float s=Math.min(w/50f,h/34f);
        if(s<1)return;
        if(s>=4)s=(float)Math.floor(s);
        int[] theme=palettes[palette%palettes.length];
        c.translate((w-48*s)/2,(h-32*s)/2);
        rect.set(-s,-s,49*s,33*s);
        paint.setColor(theme[0]);c.drawRoundRect(rect,1.35f*s,1.35f*s,paint);
        paint.setColor(theme[1]);
        float gap=s>3?Math.max(.5f,.08f*s):0;
        for(int i=0;i<1536;i++){
            boolean on=pixels!=null && pixels[i]!=0;
            paint.setAlpha(on?255:14);
            float x=i%48*s,y=i/48*s;
            c.drawRect(x+gap,y+gap,x+s-gap,y+s-gap,paint);
        }
        if(pixels==null){
            paint.setAlpha(220);paint.setTextAlign(Paint.Align.CENTER);paint.setTypeface(Typeface.MONOSPACE);
            paint.setTextSize(2.4f*s);c.drawText(message,24*s,17*s,paint);
        }
    }
}
