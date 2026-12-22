// SPDX-License-Identifier: GPL-2.0-or-later
package com.flycast.emulator;
import java.io.*;
import java.util.*;
import java.net.*;
import java.util.concurrent.*;
import static java.nio.charset.StandardCharsets.US_ASCII;

public final class LinkCheck {
    static final String IP="127.0.0.1";
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static final class State implements Room.Events {
        volatile String key,err;
        volatile int port;
        public void key(String k){key=k;}
        public void ready(String ip,int p){check(IP.equals(ip));port=p;}
        public void error(String reason){err=reason;}
        int waitPort()throws Exception{
            for(int i=0;i<100 && port==0 && err==null;i++)Thread.sleep(20);
            if(err!=null||port==0)throw new IOException("Connection "+err);
            return port;
        }
    }
    static void send(DatagramSocket socket,SocketAddress to,byte[] buf)throws Exception{
        socket.send(new DatagramPacket(buf,buf.length,to));
    }
    static DatagramPacket recv(DatagramSocket s)throws Exception{
        DatagramPacket p=new DatagramPacket(new byte[4096],4096);
        s.receive(p);return p;
    }
    static String msg(DatagramPacket p){return new String(p.getData(),0,p.getLength(),US_ASCII);}
    static DatagramSocket bind() throws Exception{
        DatagramSocket s=new DatagramSocket(0,InetAddress.getByName(IP));s.setSoTimeout(3500);return s;
    }
    static void peers(String binary,int hp,int gp,int host,int guest)throws Exception{
        Process p=new ProcessBuilder(binary,"1",""+hp,""+host).inheritIO().start();
        Process q=new ProcessBuilder(binary,"2",""+gp,""+guest).inheritIO().start();
        try{
            check(p.waitFor(16,TimeUnit.SECONDS)&&q.waitFor(16,TimeUnit.SECONDS));
            check(p.exitValue()==0 && q.exitValue()==0);
        }finally{p.destroyForcibly();q.destroyForcibly();}
    }
    public static void main(String[] args)throws Exception{
        check(LcdLayout.defaultFlip(false)==3&&LcdLayout.defaultFlip(true)==0);
        for(int i=0;i<1536;i++){
            check(LcdLayout.source(i,3)==1535-i && LcdLayout.source(i,0)==i);
            check(LcdLayout.source(LcdLayout.source(i,1),2)==1535-i);
        }
        check(LcdLayout.pitch(965,640,0)==18f && LcdLayout.pitch(965,640,1)>18f);
        System.out.println("PASS: all LCD pixels, live and standalone orientation, fit and integer");
        for(String bad:new String[]{"",":80","bad name","host:99999","a:1:2","ip:0","host:abc"}){
            try{Room.parse(bad,19713);throw new AssertionError();}catch(IOException expected){}
        }
        check(!Room.validKey("a!bcde") && Room.validKey("Ab23eF"));
        State h=new State(),g=new State();
        try(DatagramSocket server=bind(); DatagramSocket a=bind(); DatagramSocket b=bind()){
            String endpoint=IP+":"+server.getLocalPort();
            int hp=a.getLocalPort(),gp=b.getLocalPort();
            try(Room one=new Room(h,true,endpoint,"",hp); Room two=new Room(g,false,endpoint,"Ab23eF",gp)){
                one.start(true);
                DatagramPacket open=recv(server);
                check(msg(open).equals("host|Rmx5Y2FzdCBEdW8="));
                SocketAddress p1=open.getSocketAddress();
                send(server,p1,"Ab23eF".getBytes(US_ASCII));
                for(int i=0;i<100&&h.key==null;i++)Thread.sleep(10);
                check("Ab23eF".equals(h.key));
                two.start(true);
                DatagramPacket join=recv(server);
                check(msg(join).equals("rjoin|Ab23eF"));
                SocketAddress p2=join.getSocketAddress();
                send(server,p1,"START".getBytes(US_ASCII));
                send(server,p2,"OPPADDR 127.0.0.1:1234:test".getBytes(US_ASCII));
                int host=h.waitPort(),guest=g.waitPort();
                SocketAddress ah=new InetSocketAddress(IP,host),bg=new InetSocketAddress(IP,guest);
                send(a,ah,"one".getBytes(US_ASCII));
                DatagramPacket first=recv(server);
                check(p1.equals(first.getSocketAddress())&&msg(first).equals("one"));
                send(server,p2,"one".getBytes(US_ASCII));
                check(msg(recv(b)).equals("one"));
                send(b,bg,"two".getBytes(US_ASCII));
                check(msg(recv(server)).equals("two"));
                send(server,p1,"two".getBytes(US_ASCII));
                check(msg(recv(a)).equals("two"));
                System.out.println("PASS: room key, joining, preserved endpoints and bidirectional tunnel");
                if(args.length!=0){
                    a.close();b.close();
                    Thread forward=new Thread(()->{
                        try{
                            while(!server.isClosed()){
                                DatagramPacket p=recv(server);
                                send(server,p1.equals(p.getSocketAddress())?p2:p1,Arrays.copyOf(p.getData(),p.getLength()));
                            }
                        }catch(Exception e){if(!server.isClosed())throw new RuntimeException(e);}
                    });
                    forward.setDaemon(true);forward.start();
                    peers(args[0],hp,gp,host,guest);
                    System.out.println("PASS: two GGPO clients over the room bridge");
                }
            }
            if(args.length!=0){
                State d=new State(),e=new State();
                try(Room first=new Room(d,true,IP+":"+gp,"",hp);Room second=new Room(e,false,IP+":"+hp,"",gp)){
                    first.start(false);second.start(false);
                    peers(args[0],hp,gp,d.waitPort(),e.waitPort());
                    System.out.println("PASS: direct GGPO sync, input and messages");
                }
            }
        }
        State bad=new State();
        try(DatagramSocket server=bind();Room r=new Room(bad,false,IP+":"+server.getLocalPort(),"zz9999",19713)){
            r.start(true);
            send(server,recv(server).getSocketAddress(),"NOKEY".getBytes(US_ASCII));
            for(int i=0;i<100&&bad.err==null;i++)Thread.sleep(10);
            check("NOKEY".equals(bad.err)&&bad.port==0);
        }
        System.out.println("PASS: unknown room rejected");
    }
}
