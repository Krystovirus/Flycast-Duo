// SPDX-License-Identifier: GPL-2.0-or-later
package com.flycast.emulator;
import java.io.*;
import java.util.Arrays;
import java.nio.charset.StandardCharsets;

final class Card {
    static final int SIZE=131072, ROOT=255*512, FAT=254*512, DIR=253*512, END=0xfffa;
    final byte[] data;
    int blocks;
    String game;
    private static void require(boolean ok) throws IOException {
        if (!ok) throw new IOException("Invalid or unsupported VMU filesystem");
    }
    static int word(byte[] a, int i) {return (a[i]&255) | ((a[i+1]&255)<<8);}
    static void put(byte[] a, int i,int n) {a[i]=(byte)n; a[i+1]=(byte)(n>>8);}
    static byte[] read(InputStream in,int max) throws IOException {
        if(in==null) throw new IOException("Cannot open file");
        try (InputStream src=in; ByteArrayOutputStream buf=new ByteArrayOutputStream()) {
            byte[] chunk=new byte[4096];
            for(int n;(n=src.read(chunk))!=-1;) {
                if(n==0||buf.size()+n>max) throw new IOException("Unexpected file size");
                buf.write(chunk,0,n);
            }
            return buf.toByteArray();
        }
    }
    Card(byte[] b) throws IOException {
        require(b!=null && b.length==SIZE);
        data=b;
        for(int i=0;i<16;i++) require(b[ROOT+i]==0x55);
        require(word(b,ROOT+70)==254 && word(b,ROOT+72)==1 &&
                word(b,ROOT+74)==253 && word(b,ROOT+76)==13);
        boolean[] used=new boolean[241];
        for(int d=253;d>=241;d--) {
            require(word(b,FAT+2*d)==(d==241? END:d-1));
            for(int e=512*d;e<512*(d+1);e+=32) {
                int type=b[e]&255;
                if(type==0) continue;
                require(type==0xcc||type==0x33);
                int start=word(b,e+2), count=word(b,e+24);
                require(count>0 && count<=241);
                if(type==0xcc) {
                    require(start==0 && blocks==0 && count>=2 && count<=128 && word(b,e+26)==1);
                    blocks=count;
                    game=new String(b,e+4,12,StandardCharsets.US_ASCII).trim();
                }
                for(int i=0;i<count;i++) {
                    require(start<241 && !used[start]);
                    if(type==0xcc) require(start==i);
                    used[start]=true;
                    start=word(b,FAT+2*start);
                }
                require(start==END);
            }
        }
    }
    void requireGame() throws IOException {
        if(blocks==0) throw new IOException("No GAME on this VMU. Transfer a mini-game first.");
    }
    // Never let standalone software overwrite unrelated DATA, the FAT or directory.
    byte[] merge(byte[] changed,byte[] disk) throws IOException {
        requireGame();
        if (!Arrays.equals(data,disk)) throw new IOException("Card changed in Flycast. Export a copy instead.");
        require(changed!=null && changed.length==SIZE);
        for(int i=blocks*512;i<SIZE;i++)
            if(data[i]!=changed[i]) throw new IOException("Changes outside GAME. Export a copy instead.");
        new Card(changed).requireGame();
        return changed;
    }
    static byte[] fromGame(byte[] src,String name) throws IOException {
        require(src.length>=640 && src.length<=65536);
        int n=(src.length+511)/512;
        byte[] b=Arrays.copyOf(src,SIZE);
        Arrays.fill(b,ROOT,ROOT+16,(byte)0x55);
        int[] fields={255,0,255,254,1,253,13,0,200,31,0,128};
        for(int i=0;i<fields.length;i++) put(b,ROOT+64+2*i,fields[i]);
        for(int i=0;i<256;i++)
            put(b,FAT+2*i,i<n-1? i+1 : i==n-1||i==241||i>=254 ? END : i>=242? i-1:0xfffc);
        b[DIR]=(byte)0xcc;
        byte[] title=(name.replaceAll("[^a-zA-Z0-9_ -]","_")+"            ").getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(title,0,b,DIR+4,12);
        put(b,DIR+24,n);put(b,DIR+26,1);
        return new Card(b).data;
    }
    static byte[] diagnostic() throws IOException {
        // Original LC8670 code. Display each physical button as a column of dots.
        ByteArrayOutputStream code=new ByteArrayOutputStream();
        int[] init={0x23,8,0,0x23,0x27,0x80,0x23,0x4c,255,0x23,0x25,0};
        for(int i:init)code.write(i);
        int loop=code.size();
        code.write(3);code.write(0x4c);
        for(int row=0;row<16;row++) {
            int addr=128+16*(row/2)+6*(row%2);
            for (int col=1;col<5;col++) {
                code.write(0x13);code.write(addr+col);
            }
        }
        code.write(0x21);code.write(loop>>8);code.write(loop);
        byte[] src=Arrays.copyOf(code.toByteArray(),1024);
        byte[] title="DUO INPUT TEST  ".getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(title,0,src,512,title.length);
        return fromGame(src,"DUO TEST");
    }
}
