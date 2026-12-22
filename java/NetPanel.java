// SPDX-License-Identifier: GPL-2.0-or-later
package com.flycast.emulator;
import android.app.AlertDialog;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.text.InputFilter;
import android.widget.*;
import java.net.Inet4Address;

final class NetPanel {
    final Duo d;
    String address="",relay="match.dojo.ooo:8001",code="",status="";
    int delay=2,axes=2,generation;
    boolean host=true,armed,pending;
    Room room;
    TextView message;
    NetPanel(Duo d){this.d=d;}
    String tr(String en,String ru){return d.tr(en,ru);}
    String local(){
        try{
            ConnectivityManager cm=d.host.getSystemService(ConnectivityManager.class);
            LinkProperties props=cm.getLinkProperties(cm.getActiveNetwork());
            if(props!=null)for(LinkAddress l:props.getLinkAddresses())
                if(l.getAddress() instanceof Inet4Address && !l.getAddress().isLoopbackAddress())
                    return l.getAddress().getHostAddress()+":"+Room.GGPO;
        }catch(RuntimeException ignored){}
        return "UDP "+Room.GGPO;
    }
    void input(String title,String initial,int max,java.util.function.Consumer<String> fn){
        EditText field=new EditText(d.host);
        field.setSingleLine(true);field.setText(initial);field.selectAll();
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        new AlertDialog.Builder(d.host).setTitle(title).setView(field)
            .setPositiveButton(tr("OK","ОК"),(q,i)->fn.accept(field.getText().toString().trim()))
            .setNegativeButton(tr("Cancel","Отмена"),null).show();
    }
    void redraw(){if(d.tab==5&&!d.shutting)d.draw();}
    void reset(){
        generation++;
        if(room!=null)room.close();
        room=null;armed=pending=false;code="";
    }
    void cancel(){
        if(armed&&!Duo.arm(null,0,false,0,0)){
            d.report(tr("Cancel or exit the game on the main screen","Отмени запуск или выйди из игры на основном экране"));return;
        }
        reset();status="";redraw();
    }
    void tick(){
        int phase=Duo.matchState();
        if(armed&&phase==0){
            reset();status=tr("Session ended","Сеанс завершён");redraw();return;
        }
        if(d.tab!=5||message==null)return;
        int ms=Duo.ping();
        if(ms>=0)message.setText("GGPO   /   "+ms+" ms"+(armed?"    ·    "+(host?"P1":"P2")+"    ·    "+delay+" f":""));
        else if(phase==2)message.setText(tr("GGPO · synchronizing…","GGPO · синхронизация…"));
        else message.setText(status.isEmpty()?tr("Two players  /  Same game and revision","Два игрока  /  Одинаковая версия игры"):status);
    }
    void connect(boolean tunnel,boolean p1,String key){
        if(!d.idle()||d.busy||d.running||armed||pending)return;
        if(tunnel&&!p1&&!Room.validKey(key)){d.report(tr("Enter a 6-character code","Введи код из 6 символов"));return;}
        reset();
        final int request=generation;
        host=p1;pending=true;code=key;
        status=tr("Connecting…","Соединение…");redraw();
        room=new Room(new Room.Events(){
            public void key(String k){d.ui.post(()->{
                if(request!=generation||!pending)return;
                code=k;status=tr("Share this code","Сообщи код второму игроку")+"   ·   "+k;tick();
            });}
            public void error(String reason){d.ui.post(()->{
                if(request!=generation)return;
                String why="NOKEY".equals(reason)?tr("Code not found","Код не найден"):
                    "MAXCN".equals(reason)?tr("Relay full","Сервер заполнен"):reason;
                if(armed)Duo.arm(null,0,false,0,0);
                reset();status=d.localError(why);redraw();d.report(why);
            });}
            public void ready(String ip,int port){d.ui.post(()->{
                if(request!=generation)return;
                if(d.running||d.busy||!d.game.isEmpty()||!Duo.arm(ip,port,p1,delay,axes)){
                    reset();status=tr("Return to the game list","Вернись к списку игр");redraw();return;
                }
                armed=true;pending=false;
                status=(host?"P1":"P2")+"  ·  "+tr("Both players must now launch the same game","Теперь оба запустите одну и ту же игру");
                redraw();d.report(status);
            });}
        },p1,tunnel?relay:address,key,Room.GGPO);
        room.start(tunnel);
    }
    void draw(){
        ScrollView scroll=new ScrollView(d.ctx);
        LinearLayout l=d.box(false);scroll.addView(l);d.add(d.root,scroll,1);
        message=d.label("",16);message.setTextColor(d.accent);d.fixed(l,message,46);
        if(!d.game.isEmpty()||Duo.matchState()==2){
            d.fixed(l,d.label(tr("GGPO · quick chat","GGPO · быстрый чат"),14),32);
            String[] lines=d.ru?new String[]{"Привет!","Готов","Круто!","GG","Ещё?"}:new String[]{"Hello!","Ready","Nice!","GG","Rematch?"};
            LinearLayout row=d.box(true);
            for(int i=0;i<lines.length;i++){final int id=i;d.add(row,d.button(lines[i],()->Duo.quickChat(id)),1);}
            d.fixed(l,row,54);
            d.fixed(l,d.label(tr("End the match from the main screen. Duo match cards are temporary.",
                "Заверши матч на основном экране. Карты матча Duo временные."),13),48);
        }else if(armed||pending){
            if(!code.isEmpty())d.fixed(l,d.label(code,28),50);
            d.fixed(l,d.label((host?"P1":"P2")+"    ·    "+delay+" f    ·    "+(axes==2?"XY":axes==1?"X":"D-pad"),14),30);
            d.fixed(l,d.button(tr("Cancel session","Отменить сеанс"),this::cancel),48);
        }else{
            d.pair(l,tr("Host · code","Создать комнату"),()->connect(true,true,""),
                tr("Join · code","Ввести код"),()->input("Dojo Relay · "+tr("Code","Код"),"",6,k->connect(true,false,k)));
            d.fixed(l,d.button("Dojo Relay   /   "+relay,()->input(tr("Relay · DNS / IPv4:port","Сервер · DNS / IPv4:порт"),relay,220,s->{
                relay=s.isEmpty()?"match.dojo.ooo:8001":s;redraw();
            })),42);
            d.fixed(l,d.label(tr("LAN / Direct · My IP  ","LAN / Напрямую · Мой IP  ")+local(),14),30);
            d.pair(l,"P1  ·  IP",()->direct(true),"P2  ·  IP",()->direct(false));
            d.pair(l,tr("Delay   ","Задержка   ")+delay+" f",()->{delay=(delay+1)%9;redraw();},
                tr("Stick   ","Стик   ")+(axes==2?"XY":axes==1?"X":"OFF"),()->{axes=(axes+1)%3;redraw();});
            d.fixed(l,d.label(tr("Use the same Duo build, BIOS, game, region and stick. Match cards are temporary. Relay receives both IPs.",
                "Одинаковые Duo, BIOS, игра, регион и стик. Карты матча временные. Сервер видит IP игроков."),12),58);
        }
        tick();
    }
    void direct(boolean p1){
        input(tr("Other player's IPv4[:port]","IPv4 второго игрока[:порт]"),address,90,s->{
            address=s;connect(false,p1,"");
        });
    }
}
