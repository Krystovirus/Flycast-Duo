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
        // One 2-block GAME plus a separate fragmented user save.
        byte[] mixed=src.clone();
        int file=Card.DIR+32;
        mixed[file]=0x33;
        Card.put(mixed,file+2,199);
        Card.put(mixed,file+24,2);
        Card.put(mixed,Card.FAT+2*199,17);
        Card.put(mixed,Card.FAT+2*17,Card.END);
        Arrays.fill(mixed,17*512,18*512,(byte)0x5a);
        Card full=new Card(mixed);
        byte[] after=mixed.clone(); after[511]=42;
        byte[] merged=full.merge(after,mixed.clone());
        if (merged[511]!=42||merged[17*512]!=0x5a||mixed[511]!=0) throw new AssertionError();
        byte[] conflict=mixed.clone();conflict[199*512]=11;
        reject(()-> full.merge(after,conflict));
        reject(()-> full.merge(after,null));
        for(int i:new int[]{17*512,199*512,Card.DIR+4,Card.FAT,Card.ROOT+80}){
            byte[] unsafe=after.clone();unsafe[i]^=1;
            reject(()-> full.merge(unsafe,mixed));
        }
        byte[] overlap=mixed.clone();Card.put(overlap,file+2,0);
        reject(()-> new Card(overlap));
        byte[] systemBlock=mixed.clone();Card.put(systemBlock,file+2,241);
        reject(()-> new Card(systemBlock));
        byte[] brokenDirectory=mixed.clone();Card.put(brokenDirectory,Card.FAT+2*253,253);
        reject(()-> new Card(brokenDirectory));
        reject(()-> Card.fromGame(new byte[639],"short"));
        reject(()-> Card.fromGame(new byte[65537],"big"));
        if(new Card(Card.fromGame(new byte[65536],"FULL")).blocks!=128) throw new AssertionError();
        System.out.println("PASS: fragmented saves, offline cards, unrelated metadata, overlaps and VMS limits");
        for (String path:args) new Card(Card.read(new FileInputStream(path),Card.SIZE));
        System.out.println("PASS: VMU filesystem, isolated game writes, conflicts, cycles, duplicate games, size limits");
    }
}
