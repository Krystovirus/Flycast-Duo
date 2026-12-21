// SPDX-License-Identifier: GPL-2.0-or-later
package com.flycast.emulator;

import android.media.*;
import android.os.*;
import android.util.AtomicFile;
import java.io.*;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

// libEVMU is used from one worker only, including each device create/destroy.
final class Mini {
    interface Listener {
        void frame(byte[] pixels);
        void report(String text);
        void state(boolean active);
    }
    static final HandlerThread thread = new HandlerThread("LC8670");
    static final Handler worker;
    static { thread.start(); worker=new Handler(thread.getLooper()); }
    final Handler ui=new Handler(Looper.getMainLooper());
    final AtomicBoolean painting=new AtomicBoolean();
    final File folder;
    final Listener sink;
    final byte[] pixels=new byte[1536];
    final short[] sound=new short[480];
    volatile int keys;
    volatile boolean mute;
    volatile boolean paused, done;
    boolean active;
    long next,last;
    byte[] stored;
    AudioTrack audio;
    Mini(File folder,Listener sink){this.folder=folder;this.sink=sink;}
    File file(String name){return new File(folder,name);}
    static void save(File path,byte[] data)throws IOException {
        AtomicFile af=new AtomicFile(path);
        FileOutputStream out=af.startWrite();
        try {out.write(data);out.getFD().sync();af.finishWrite(out);}
        catch(IOException ex){af.failWrite(out);throw ex;}
    }
    byte[] read(String name) throws IOException {
        return Card.read(new AtomicFile(file(name)).openRead(),Card.SIZE);
    }
    void say(String text){ui.post(()->{if(!done)sink.report(text);});}
    void launch(boolean firmware) {
        worker.post(()->{
            if(done || active) return;
            try {
                byte[] bin=read("work.bin");
                Card card=new Card(bin);
                if(!firmware)card.requireGame();
                File bios=file("vmu.rom");
                if(firmware && bios.length()!=65536)throw new IOException("VMU BIOS · 64 KiB");
                System.loadLibrary("duovmu");
                if(!Duo.boot(bin,firmware?bios.getPath():null)) throw new IOException("VMU boot failed · check BIOS");
                stored=bin; active=true; next=last=SystemClock.uptimeMillis();
                ui.post(()->{if(!done)sink.state(true);});
                tick.run();
            } catch(IOException|RuntimeException|LinkageError ex) {
                say(ex.toString());
                ui.post(()->{if(!done)sink.state(false);});
            }
        });
    }
    void checkpoint() {
        if(!active)return;
        try {
            byte[] updated=Duo.dump();
            if(updated==null)throw new IOException("Flash read failed");
            if(!Arrays.equals(stored,updated)){
                new Card(updated);
                save(file("work.bin"),updated);stored=updated;
            }
        }catch(IOException ex){say("VMU save · "+ex.getMessage());}
    }
    void silence(){
        if(audio!=null){audio.release();audio=null;}
    }
    void play() {
        if(mute){silence();return;}
        try {
            if(audio==null){
                int min=AudioTrack.getMinBufferSize(24000,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT);
                if(min<0){mute=true;return;}
                audio=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(24000)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(Math.max(3840,min)).build();
                audio.play();
            }
            audio.write(sound,0,sound.length,AudioTrack.WRITE_NON_BLOCKING);
        }catch(RuntimeException e){mute=true;silence();}
    }
    final Runnable tick=new Runnable(){public void run(){
        if(!active||done)return;
        long now=SystemClock.uptimeMillis();
        if(paused){next=now;worker.postDelayed(this,60);return;}
        Duo.step(keys,pixels,sound);play();
        if(painting.compareAndSet(false,true)){
            byte[] snapshot=pixels.clone();
            ui.post(()->{painting.set(false);if(!done)sink.frame(snapshot);});
        }
        if(now-last>2500){checkpoint();last=now;}
        next=Math.max(next+20,now-30);
        worker.postAtTime(this,next);
    }};
    void pause(){paused=true;keys=0;worker.post(()->{silence();checkpoint();});}
    void stop(){
        worker.post(()->{
            worker.removeCallbacks(tick);
            silence();checkpoint();
            if(active)Duo.end();
            active=false;keys=0;
            ui.post(()->{if(!done)sink.state(false);});
        });
    }
}
