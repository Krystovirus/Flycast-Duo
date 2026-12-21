package com.flycast.emulator;
import java.io.*;
import java.util.Arrays;

public final class CardCheck {
    interface Operation {void perform() throws IOException;}
    static void reject(Operation op) throws Exception {
        try { op.perform(); throw new AssertionError("Unexpected acceptance"); }
        catch(IOException ok) {}
    }
    public static void main(String[] args) throws Exception {
        byte[] src=Card.diagnostic();
        Card original=new Card(src);
        if (!original.game.equals("DUO TEST")||original.blocks!=2) throw new AssertionError();
        byte[] work=src.clone(); work[1023]++;
        if (original.merge(work,src)[1023]!=1 || src[1023]!=0) throw new AssertionError();
        reject(()-> original.merge(work,work));
        work[1024]++;
        reject(()-> original.merge(work,src));
        byte[] bad=src.clone();
        Card.put(bad,Card.FAT,0);
        reject(()-> new Card(bad));
        reject(()-> new Card(new byte[131071]));
        reject(()-> Card.read(new ByteArrayInputStream(src),65536));
        byte[] plain=src.clone();plain[Card.DIR]=0x33;
        reject(()->new Card(plain).requireGame());
        byte[] duplicate=src.clone();
        System.arraycopy(src,Card.DIR,duplicate,Card.DIR+32,32);
        reject(()->new Card(duplicate));
        for (String file:args) new Card(Card.read(new FileInputStream(file),Card.SIZE));
        System.out.println("PASS: VMU filesystem, isolated game writes, conflicts, cycles, duplicate games, size limits");
    }
}
