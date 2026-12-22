// SPDX-License-Identifier: GPL-2.0-or-later
package com.flycast.emulator;

import java.io.*;
import java.net.*;
import java.util.Base64;
import java.util.concurrent.TimeUnit;
import static java.nio.charset.StandardCharsets.US_ASCII;

// Flycast Dojo relay protocol, tunnel mode. No opponent addresses are followed.
// Keep the registered UDP endpoint alive throughout the GGPO session.
final class Room implements AutoCloseable {
    interface Events {
        void key(String code);
        void ready(String address,int port);
        void error(String reason);
    }
    static final int GGPO=19713;
    final Events events;
    final boolean host;
    final String server, code;
    final int local;
    volatile DatagramSocket relay,bridge;
    volatile boolean stopped;
    Room(Events e,boolean host,String server,String code,int local){
        this.events=e;this.host=host;this.server=server;this.code=code;this.local=local;
    }
    static String[] parse(String address,int defaultPort) throws IOException {
        String[] parts=address.trim().split(":",-1);
        if(parts.length>2||parts[0].length()>253||!parts[0].matches("[a-zA-Z0-9][a-zA-Z0-9.-]*"))
            throw new IOException("IPv4 / DNS");
        int port=defaultPort;
        if(parts.length==2){
            if(!parts[1].matches("[0-9]{1,5}"))throw new IOException("Port 1–65535");
            port=Integer.parseInt(parts[1]);
            if(port<=0||port>65535)throw new IOException("Port 1–65535");
        }
        return new String[]{parts[0],""+port};
    }
    static Inet4Address resolve(String name) throws IOException {
        for(InetAddress addr:InetAddress.getAllByName(name))
            if(addr instanceof Inet4Address&&!addr.isAnyLocalAddress()&&!addr.isMulticastAddress()
                &&!"255.255.255.255".equals(addr.getHostAddress()))return (Inet4Address)addr;
        throw new IOException("IPv4");
    }
    static boolean validKey(String s){return s.matches("[A-Za-z0-9]{6}");}
    static String command(boolean host,String key)throws IOException{
        if(host)return "host|"+Base64.getEncoder().encodeToString("Flycast Duo".getBytes(US_ASCII));
        if(!validKey(key))throw new IOException("Relay key · 6");
        return "rjoin|"+key;
    }
    synchronized void fail(String reason){
        if(!stopped){close();events.error(reason);}
    }
    @Override public synchronized void close(){
        stopped=true;
        if(relay!=null)relay.close();
        if(bridge!=null)bridge.close();
    }
    void start(boolean tunnel){
        new Thread(()->{
            try {
                String[] endpoint=parse(server,tunnel?8001:GGPO);
                Inet4Address peer=resolve(endpoint[0]);
                int port=Integer.parseInt(endpoint[1]);
                if(stopped)return;
                if(!tunnel){
                    if(peer.isLoopbackAddress()&&port==local)throw new IOException("Peer IP");
                    events.ready(peer.getHostAddress(),port);
                    return;
                }
                InetAddress loop=InetAddress.getByName("127.0.0.1");
                byte[] req=command(host,code).getBytes(US_ASCII);
                synchronized(this){
                    if(stopped)return;
                    relay=new DatagramSocket();
                    relay.connect(peer,port);
                    relay.setSoTimeout(1000);
                    bridge=new DatagramSocket(0,loop);
                    bridge.connect(loop,local);
                    bridge.setSoTimeout(1000);
                }
                relay.send(new DatagramPacket(req,req.length));
                long deadline=System.nanoTime()+TimeUnit.MINUTES.toNanos(3);
                boolean matched=false;
                while(!stopped&&System.nanoTime()<deadline){
                    DatagramPacket pkt=new DatagramPacket(new byte[512],512);
                    try{relay.receive(pkt);}catch(SocketTimeoutException timeout){continue;}
                    String msg=new String(pkt.getData(),0,pkt.getLength(),US_ASCII).trim();
                    if(msg.startsWith("NOKEY")||msg.startsWith("MAXCN"))throw new IOException(msg.substring(0,5));
                    if(msg.startsWith("START")||msg.startsWith("OPPADDR")){
                        matched=true;break;
                    }
                    if(host&&validKey(msg)) events.key(msg);
                }
                if(stopped)return;
                if(!matched)throw new IOException("Relay timeout");
                events.ready(loop.getHostAddress(),bridge.getLocalPort());
                new Thread(()->pump(bridge,relay),"Duo-UDP-out").start();
                pump(relay,bridge);
            }catch(IOException|RuntimeException ex){fail(ex.getMessage()!=null?ex.getMessage():"UDP");}
        },"Duo-connect").start();
    }
    private void pump(DatagramSocket from,DatagramSocket to){
        byte[] bytes=new byte[4096];
        DatagramPacket pkt=new DatagramPacket(bytes,bytes.length);
        while(!stopped){
            try{
                pkt.setLength(bytes.length);
                from.receive(pkt);
                int n=pkt.getLength();
                if(n==0||n==bytes.length)continue;
                if(from==relay && n<=512) {
                    String prefix=new String(bytes,0,Math.min(n,7),US_ASCII);
                    if(prefix.startsWith("START")||prefix.startsWith("PING")||prefix.startsWith("PONG")
                       ||prefix.startsWith("OPPADDR")||prefix.startsWith("RPONG"))continue;
                }
                to.send(new DatagramPacket(bytes,n));
            }catch(SocketTimeoutException e){
                // Cancellation is handled by close().
            }catch(PortUnreachableException e){
                // The other player can boot before the local game binds UDP.
                if(from==relay){fail("Relay unreachable");return;}
            }catch(IOException|RuntimeException ex){fail("UDP");return;}
        }
    }
}
