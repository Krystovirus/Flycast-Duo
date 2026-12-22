// SPDX-License-Identifier: GPL-2.0-or-later
package io.github.krystovirus.flycastduo.qa;

import android.app.*;
import android.content.*;
import android.hardware.display.*;
import android.media.ImageReader;
import android.media.Image;
import android.os.*;
import android.view.*;
import android.widget.TextView;
import java.util.Arrays;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;

public final class Probe extends Instrumentation {
    Activity a;
    Object duo;
    VirtualDisplay display;
    ImageReader images;

    @Override public void onCreate(Bundle b) {super.onCreate(b);start();}
    static Object field(Object o,String name) throws Exception {
        java.lang.reflect.Field f=o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }
    <T>T ui(Callable<T> code) throws Exception {
        FutureTask<T> t=new FutureTask<>(code);
        runOnMainSync(t);
        return t.get();
    }
    void expect(String name,Callable<Boolean> check) throws Exception {
        for(int i=0;i<80;i++){
            if(ui(check)){
                android.util.Log.i("DuoQA","PASS "+name);
                return;
            }
            SystemClock.sleep(120);
        }
        throw new AssertionError(name);
    }
    static View find(View v,String label){
        if(v instanceof TextView && label.contentEquals(((TextView)v).getText()))return v;
        if(v instanceof ViewGroup){
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++){
                View found=find(group.getChildAt(i),label);
                if(found!=null)return found;
            }
        }
        return null;
    }
    void click(String label) throws Exception {
        expect(label,()->{
            View v=find((View)field(duo,"root"),label);
            return v!=null && v.performClick();
        });
    }
    byte[] lcd() throws Exception {
        Object panel=field(duo,"lcd");
        byte[] p=panel==null?null:(byte[])field(panel,"pixels");
        return p==null?null:p.clone();
    }
    void probe() throws Exception {
        Context c=getTargetContext();
        Intent app=new Intent(Intent.ACTION_MAIN).setClassName(c,"com.flycast.emulator.NativeGLActivity");
        app.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        a=startActivitySync(app);
        duo=field(a,"duo");
        expect("resumed",()->Boolean.TRUE.equals(field(duo,"resumed")));
        ui(()->{
            images=ImageReader.newInstance(960,640,android.graphics.PixelFormat.RGBA_8888,3);
            images.setOnImageAvailableListener(r->{
                Image frame=r.acquireLatestImage();
                if(frame!=null)frame.close();
            },new Handler(Looper.getMainLooper()));
            DisplayManager manager=a.getSystemService(DisplayManager.class);
            display=manager.createVirtualDisplay("Flycast QA",960,640,200,images.getSurface(),
                DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION | DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY);
            return true;
        });
        expect("presentation",()->{
            Presentation screen=(Presentation)field(duo,"screen");
            return screen!=null && screen.isShowing() && screen.getDisplay().getDisplayId()==display.getDisplay().getDisplayId()
                && ((View)field(duo,"lcd")).getWidth()>0;
        });
        click("Cards");
        click("Button test");
        SystemClock.sleep(1300);
        click("Play GAME");
        expect("LC8670 started",()->Boolean.TRUE.equals(field(duo,"running")));
        expect("LCD pixels",()->{
            byte[] p=lcd();
            if(p==null||p.length!=1536)return false;
            for(byte b:p)if(b!=0)return true;
            return false;
        });
        byte[] base=ui(this::lcd);
        ui(()->a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BUTTON_A)));
        expect("A press",()->lcd()!=null && !Arrays.equals(base,lcd()));
        ui(()->a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_BUTTON_A)));
        expect("A release",()->Arrays.equals(base,lcd()));
        ui(()->{display.release();return true;});
        expect("fallback after disconnect",()->field(duo,"screen")==null && field(duo,"local")!=null);
        click("Finish");
        expect("stopped",()->!Boolean.TRUE.equals(field(duo,"running"))&&!Boolean.TRUE.equals(field(duo,"busy")));
        click("Play GAME");
        expect("restart on main display",()->Boolean.TRUE.equals(field(duo,"running")) && Arrays.equals(base,lcd()));
        click("Finish");
        expect("shutdown",()->!Boolean.TRUE.equals(field(duo,"running")));
    }
    @Override public void onStart(){
        Bundle out=new Bundle();
        try {
            probe();
            out.putString("result","DUO_PROBE_OK");
            finish(Activity.RESULT_OK,out);
        } catch(Throwable ex){
            android.util.Log.e("DuoQA","Android test failed",ex);
            out.putString("failure",android.util.Log.getStackTraceString(ex));
            finish(Activity.RESULT_CANCELED,out);
        }
    }
}
