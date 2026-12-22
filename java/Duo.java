// SPDX-License-Identifier: GPL-2.0-or-later
package com.flycast.emulator;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfRenderer;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.*;
import android.util.AtomicFile;
import android.view.*;
import android.widget.*;
import com.flycast.emulator.emu.JNIdc;
import com.flycast.emulator.periph.InputDeviceManager;
import java.io.*;
import java.util.Arrays;
import java.util.Locale;
import static java.nio.charset.StandardCharsets.UTF_8;

final class Duo implements DisplayManager.DisplayListener, Mini.Listener {
    static native boolean arm(String ip,int port,boolean host,int delay,int axes);
    static native int matchState();
    static native int ping();
    static native void quickChat(int line);
    final NetPanel net=new NetPanel(this);
    static native boolean live(int i,byte[] pixels);
    static native byte[] status(int field);
    static native void action(int op);
    static native byte[] card(int i);
    static native boolean commit(int i,byte[] before,byte[] after);
    static native boolean boot(byte[] data,String bios);
    static native void step(int buttons,byte[] pixels,short[] pcm);
    static native byte[] dump();
    static native void end();

    static final int OPEN=6710,BIOS=6711,EXPORT=6712,GUIDE=6713,VMS=6714,BACKUP=6715;
    final Activity host;
    final ViewGroup top;
    final DisplayManager dm;
    final SharedPreferences prefs;
    final Handler ui=new Handler(Looper.getMainLooper());
    final Mini mini;
    final TextView chip;
    final byte[] livePixels=new byte[1536];
    boolean ru, guideRu;
    static final String PANEL_LANGUAGE="panelLanguage", GUIDE_LANGUAGE="guideLanguage";
    static final String[] MODES={"auto","ru","en"};
    boolean russian(String key){
        String mode=prefs.getString(key,"auto");
        return "ru".equals(mode) || (!"en".equals(mode) && "ru".equals(Locale.getDefault().getLanguage()));
    }
    void readLanguages(){
        ru=russian(PANEL_LANGUAGE);
        guideRu=russian(GUIDE_LANGUAGE);
    }
    void languageRow(LinearLayout list,boolean guide){
        String key=guide?GUIDE_LANGUAGE:PANEL_LANGUAGE;
        String active=prefs.getString(key,"auto");
        String[] names={tr("System","Система"),"Русский","English"};
        String title=guide?tr("VMU guide language","Язык инструкций VMU"):tr("Second screen language","Язык второго экрана");
        fixed(list,label(title,13),27);
        LinearLayout row=box(true);
        fixed(list,row,46);
        for(int i=0;i<MODES.length;i++){
            String mode=MODES[i];
            TextView choice=button(names[i],()->{
                prefs.edit().putString(key,mode).apply();
                readLanguages();
                draw();
            });
            choice.setSelected(active.equals(mode));
            choice.setContentDescription(title+" · "+names[i]);
            if(choice.isSelected())highlight(choice);
            add(row,choice,1);
        }
    }
    String localError(String message){
        if(!ru||message==null)return message;
        switch(message){
        case "Invalid or unsupported VMU filesystem":return "Неподдерживаемая или повреждённая файловая система VMU";
        case "Cannot open file":return "Не удалось открыть файл";
        case "Unexpected file size":return "Неверный размер файла";
        case "No GAME on this VMU. Transfer a mini-game first.":return "На этой VMU нет GAME. Сначала перенеси мини-игру.";
        case "Card changed in Flycast. Export a copy instead.":return "Карта изменилась в Flycast. Экспортируй копию.";
        case "Changes outside GAME. Export a copy instead.":return "Есть изменения за пределами GAME. Экспортируй копию.";
        case "Storage unavailable":return "Хранилище недоступно";
        case "Flash read failed":return "Ошибка чтения флеш-памяти";
        case "VMU boot failed · check BIOS":return "Не удалось запустить VMU. Проверь BIOS.";
        case "VMU BIOS · 64 KiB":return "BIOS VMU · 64 КиБ";
        case "Relay timeout":return "Сервер не ответил вовремя";
        case "Relay unreachable":return "Ретранслятор недоступен";
        case "Port 1–65535":return "Введи порт от 1 до 65535";
        case "Peer IP":return "Укажи адрес второго игрока";
        default:return message.startsWith("VMU save · ")? "Сохранение VMU · "+localError(message.substring("VMU save · ".length())):message;
        }
    }
    final int surface=0xff111722, tile=0xff202b3b, text=0xfff0f3f9, accent=0xffff8959;
    Presentation screen;
    Dialog local;
    LinearLayout root;
    Context ctx;
    Matrix lcd;
    TextView info;
    String game="", stats="", guideKey;
    int tab,slot,held,touch,hat,page;
    long nextInfo;
    boolean resumed,running,busy,expanded,shutting,hidden;
    Uri document;
    Bitmap image;
    int mouseX,mouseY;
    boolean clicking;
    final String[] slots={"A1","A2","B1","B2","C1","C2","D1","D2"};

    Duo(Activity activity,ViewGroup layout){
        host=activity;top=layout;ctx=host;dm=host.getSystemService(DisplayManager.class);
        prefs=host.getSharedPreferences("flycast-duo",0);
        readLanguages();
        guideKey=prefs.getString("lastVmuGuide",GuideBook.EMPTY);
        mini=new Mini(new File(host.getFilesDir(),"duo-vmu"),this);
        mini.folder.mkdirs();mini.mute=prefs.getBoolean("mute",false);
        slot=prefs.getInt("slot",0);
        chip=button("VMU",this::fallback);
        chip.setAlpha(.8f);chip.setTextSize(11);chip.setPadding(0,0,0,0);
        RelativeLayout.LayoutParams lp=new RelativeLayout.LayoutParams(dp(54),dp(32));
        lp.addRule(RelativeLayout.ALIGN_PARENT_RIGHT);lp.addRule(RelativeLayout.CENTER_VERTICAL);
        layout.addView(chip,lp);
        chip.setOnLongClickListener(v->{v.setVisibility(View.GONE);hidden=true;return true;});
    }
    String tr(String en,String russian){return ru?russian:en;}
    int dp(int d){return Math.round(ctx.getResources().getDisplayMetrics().density*d);}
    void resume(){
        if(resumed||shutting)return;
        readLanguages();
        resumed=true;mini.paused=false;dm.registerDisplayListener(this,ui);
        refresh();ui.post(tick);
    }
    void release(){
        held=touch=hat=0;mini.keys=0;
        if(clicking){mouse(mouseX,mouseY,0);clicking=false;}
    }
    void pause(){
        resumed=false;release();ui.removeCallbacks(tick);dm.unregisterDisplayListener(this);
        mini.pause();closePanel();
    }
    void destroy(){shutting=true;if(net.armed)arm(null,0,false,0,0);net.reset();pause();mini.done=true;mini.stop();}
    void closePanel(){
        if(screen!=null){Presentation old=screen;screen=null;old.dismiss();}
        if(local!=null){Dialog old=local;local=null;old.dismiss();}
        root=null;lcd=null;info=null;ctx=host;image=null;
    }
    public void onDisplayAdded(int id){refresh();}
    public void onDisplayChanged(int id){refresh();}
    public void onDisplayRemoved(int id){refresh();}
    void refresh(){
        if(!resumed||host.isFinishing())return;
        int primary=host.getWindowManager().getDefaultDisplay().getDisplayId();
        Display chosen=null;
        if(prefs.getBoolean("dual",true)&&(!prefs.getBoolean("gameOnly",false)||!game.isEmpty()||running||busy)){
            for(Display d:dm.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION))
                if(d.isValid() && d.getDisplayId()!=primary && d.getState()==Display.STATE_ON){chosen=d;break;}
        }
        if(screen!=null && chosen!=null && chosen.getDisplayId()==screen.getDisplay().getDisplayId() && screen.isShowing())return;
        if(screen!=null){release();closePanel();}
        if(chosen!=null){
            closePanel();
            try{
                screen=new Presentation(host,chosen,android.R.style.Theme_Material_NoActionBar_Fullscreen);
                screen.getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                attach(screen);screen.show();chip.setVisibility(View.GONE);return;
            }catch(WindowManager.InvalidDisplayException|WindowManager.BadTokenException e){closePanel();}
        }
        chip.setVisibility(hidden&&!running?View.GONE:View.VISIBLE);
        if(running && local==null)fallback();
    }
    void fallback(){
        if(!resumed || screen!=null || local!=null)return;
        Dialog d=new Dialog(host,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        local=d;attach(d);d.setCanceledOnTouchOutside(false);
        d.setOnDismissListener(x->{if(local==d){local=null;root=null;info=null;lcd=null;ctx=host;image=null;release();if(running)stopMini();}});
        d.setOnKeyListener((x,k,e)->key(e));
        d.show();
    }
    void attach(Dialog d){
        ctx=d.getContext();root=box(false);root.setBackgroundColor(surface);root.setPadding(dp(6),dp(5),dp(6),dp(6));
        d.setContentView(root);draw();
    }
    LinearLayout box(boolean horizontal){
        LinearLayout l=new LinearLayout(ctx);l.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);l.setMotionEventSplittingEnabled(true);return l;
    }
    void add(LinearLayout parent,View child,float weight){
        boolean h=parent.getOrientation()==LinearLayout.HORIZONTAL;
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(h?0:-1,h?-1:0,weight);
        p.setMargins(dp(2),dp(2),dp(2),dp(2));parent.addView(child,p);
    }
    void fixed(LinearLayout parent,View child,int height){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(height));p.setMargins(0,dp(2),0,dp(2));parent.addView(child,p);
    }
    GradientDrawable bg(int color){GradientDrawable b=new GradientDrawable();b.setColor(color);b.setCornerRadius(dp(10));return b;}
    TextView label(String t,int size){
        TextView v=new TextView(ctx);v.setText(t);v.setTextSize(size);v.setTextColor(text);v.setGravity(Gravity.CENTER);
        v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));v.setMaxLines(2);return v;
    }
    TextView button(String title,Runnable run){
        TextView b=label(title,14);b.setPadding(dp(4),0,dp(4),0);
        b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x44ffffff),bg(tile),null));
        b.setFocusable(true);b.setOnClickListener(v->run.run());b.setContentDescription(title);return b;
    }
    void highlight(TextView t){t.setBackground(bg(accent));t.setTextColor(surface);}
    String k(String name){return "profile:"+game+":"+name;}
    String statusLine(){return (game.isEmpty()?"FLYCAST  /  DUO":game)+"    "+stats;}
    void draw(){
        if(root==null)return;
        release();root.removeAllViews();lcd=null;info=null;image=null;
        if(tab==0 && expanded){
            setupLcd();
            lcd.setOnClickListener(v->{expanded=false;draw();});add(root,lcd,1);return;
        }
        LinearLayout nav=box(true);
        if(running||busy){
            add(nav,label("VMU    /    "+tr("Standalone","Мини-игра"),15),3);
            add(nav,button(mini.mute?tr("♪ OFF","♪ ВЫКЛ"):tr("♪ ON","♪ ВКЛ"),()->{mini.mute=!mini.mute;prefs.edit().putBoolean("mute",mini.mute).apply();draw();}),1);
            add(nav,button(tr("Finish","Завершить"),this::stopMini),1.5f);
        }else{
            String[] names={"VMU",tr("Cards","Карты"),tr("Panel","Панель"),tr("Touch","Сенсор"),tr("Guide","Гид"),tr("Online","Сеть")};
            for(int i=0;i<names.length;i++){
                final int j=i;
                TextView v=button(names[i],()->{tab=j;expanded=false;page=0;prefs.edit().putInt(k("tab"),j).apply();draw();});
                if(tab==i)highlight(v);add(nav,v,1);
            }
            if(local!=null)add(nav,button("×",()->local.dismiss()),.55f);
        }
        fixed(root,nav,38);
        if(running||busy||tab==0)display();
        else if(tab==1)cards();
        else if(tab==2)panel();
        else if(tab==3)pad();
        else if(tab==5)net.draw();
        else guide();
        if(!running&&!busy){info=label(statusLine(),11);info.setTextColor(0xff9caec2);fixed(root,info,20);}
    }
    String displayKey(){return running||busy?"mini":"live";}
    void setupLcd(){
        lcd=new Matrix(ctx);lcd.palette=prefs.getInt("palette",0);
        lcd.scale=prefs.getInt("scale",0);
        lcd.flip=prefs.getInt(displayKey()+"Flip",LcdLayout.defaultFlip(running||busy));
        lcd.setOnLongClickListener(v->{lcdSettings();return true;});
    }
    void lcdSettings(){
        String key=displayKey()+"Flip";
        int flip=lcd.flip;
        String[] choices={tr("Integer pixels","Целые пиксели"),tr("Fit","По размеру"),tr("Stretch","Растянуть"),
            tr("Normal","Без поворота"),tr("Mirror horizontally","Отразить по горизонтали"),
            tr("Mirror vertically","Отразить по вертикали"),"180°"};
        choices[lcd.scale]="✓  "+choices[lcd.scale];choices[3+flip]="✓  "+choices[3+flip];
        new AlertDialog.Builder(host).setTitle(running?"VMU · GAME":"VMU · Dreamcast")
            .setItems(choices,(dialog,i)->{
                if(i<3)prefs.edit().putInt("scale",i).apply();
                else prefs.edit().putInt(key,i-3).apply();
                draw();
            }).show();
    }
    void rememberGuide(String id,String hint){
        if(id.isEmpty())return;
        String next=GuideBook.identify(id,hint);
        if(!next.equals(guideKey)){
            guideKey=next;
            prefs.edit().putString("lastVmuGuide",next).apply();
        }
    }
    void showGuide(GuideBook g){
        if(g==null||g.program.isEmpty())return;
        new AlertDialog.Builder(host).setTitle(g.title+" · "+g.program)
            .setMessage(g.instructions(guideRu,slots[slot])).setPositiveButton(guideRu?"ОК":"OK",null).show();
    }
    void guideIndex(){
        java.util.ArrayList<GuideBook> guides=new java.util.ArrayList<>();
        for(GuideBook g:GuideBook.all)if(!g.program.isEmpty())guides.add(g);
        java.util.Collections.sort(guides,(a,b)->a.title.compareToIgnoreCase(b.title));
        String[] names=new String[guides.size()];
        for(int i=0;i<names.length;i++)names[i]=guides.get(i).title+" · "+guides.get(i).program;
        new AlertDialog.Builder(host).setTitle(tr("VMU guides","Инструкции VMU"))
            .setItems(names,(dialog,i)->showGuide(guides.get(i))).show();
    }
    void guideRow(LinearLayout list){
        GuideBook current=GuideBook.lookup(guideKey);
        String title=GuideBook.caption(guideKey,guideRu);
        if(game.isEmpty()&&!guideKey.equals(GuideBook.EMPTY))title=(guideRu?"Последняя игра · ":"Last game · ")+title;
        if(current==null||current.program.isEmpty())fixed(list,label(title,14),48);
        else fixed(list,button(title+"  ›",()->showGuide(current)),52);
    }
    void display(){
        LinearLayout row=box(true);add(root,row,1);
        setupLcd();
        lcd.setOnClickListener(v->{if(!busy){expanded=true;tab=0;draw();}});
        if(!running&&!busy){
            add(row,lcd,3);
            LinearLayout side=box(false);add(row,side,1);
            add(side,button("VMU   "+slots[slot]+"   ›",()->{slot=(slot+1)%8;prefs.edit().putInt("slot",slot).putInt(k("slot"),slot).apply();draw();}),1);
            add(side,button(tr("LCD color","Цвет LCD"),()->{prefs.edit().putInt("palette",(lcd.palette+1)%4).apply();draw();}),1);
            add(side,button(tr("LCD layout","Вид LCD"),this::lcdSettings),1);
            add(side,button(tr("Mini-games","Мини-игры"),()->{tab=1;draw();}),1);
            add(side,button(tr("Settings","Настройки"),()->action(0)),1);
        }else{
            LinearLayout left=box(false),right=box(false);
            add(row,left,1.3f);add(row,lcd,3.8f);add(row,right,1.3f);
            add(left,press("▲",1),1);LinearLayout mid=box(true);add(left,mid,1);
            add(mid,press("◀",4),1);add(mid,press("▶",8),1);add(left,press("▼",2),1);
            add(right,press("A",16),1);add(right,press("B",32),1);
            LinearLayout bottom=box(true);fixed(root,bottom,37);
            add(bottom,button("LCD",this::lcdSettings),1);add(bottom,press(tr("MODE","РЕЖИМ"),64),1);add(bottom,press(tr("SLEEP","СОН"),128),1);
        }
    }
    TextView press(String t,int mask){
        TextView v=button(t,()->{});
        v.setOnTouchListener((b,e)->{
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:touch|=mask;b.setBackground(bg(0xffcd623b));break;
                case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:touch&=~mask;b.setBackground(bg(tile));break;
            }
            updateKeys();return true;
        });return v;
    }
    void updateKeys(){mini.keys=held|touch|hat;}
    boolean stick(MotionEvent e){
        if(!running || !e.isFromSource(InputDevice.SOURCE_JOYSTICK))return false;
        float x=e.getAxisValue(MotionEvent.AXIS_HAT_X),y=e.getAxisValue(MotionEvent.AXIS_HAT_Y);
        if(x==0 && y==0){x=e.getAxisValue(MotionEvent.AXIS_X);y=e.getAxisValue(MotionEvent.AXIS_Y);}
        hat=(x<-.45?4:x>.45?8:0)|(y<-.45?1:y>.45?2:0);updateKeys();return true;
    }
    boolean key(KeyEvent e){
        if(!running)return false;
        int m;
        switch(e.getKeyCode()){
            case KeyEvent.KEYCODE_DPAD_UP:m=1;break;
            case KeyEvent.KEYCODE_DPAD_DOWN:m=2;break;
            case KeyEvent.KEYCODE_DPAD_LEFT:m=4;break;
            case KeyEvent.KEYCODE_DPAD_RIGHT:m=8;break;
            case KeyEvent.KEYCODE_BUTTON_A:m=16;break;
            case KeyEvent.KEYCODE_BUTTON_B:m=32;break;
            case KeyEvent.KEYCODE_BUTTON_START:m=64;break;
            case KeyEvent.KEYCODE_BUTTON_SELECT:m=128;break;
            case KeyEvent.KEYCODE_BACK:if(e.getAction()==KeyEvent.ACTION_UP)stopMini();return true;
            default:return false;
        }
        if(e.getAction()==KeyEvent.ACTION_UP)held&=~m;else held|=m;
        updateKeys();return true;
    }
    final Runnable tick=new Runnable(){public void run(){
        if(!resumed)return;
        long now=SystemClock.uptimeMillis();
        if(now>=nextInfo){
            String key=new String(status(0),UTF_8);
            if(!game.equals(key)){
                if((running||busy)&&!key.isEmpty())stopMini();
                rememberGuide(key,new String(status(2),UTF_8));
                game=key;slot=prefs.getInt(k("slot"),prefs.getInt("slot",0));
                if(net.pending&&!key.isEmpty())net.reset();
                tab=prefs.getInt(k("tab"),0);expanded=false;page=0;
                if(prefs.getBoolean("gameOnly",false))refresh();
                draw();
            }
            net.tick();
            stats=new String(status(1),UTF_8);
            if(ru)stats=stats.replace("SLOT ","СЛОТ ");
            if(info!=null)info.setText(statusLine());
            nextInfo=now+600;
        }
        if(!running && !busy && lcd!=null) {
            boolean ok=live(slot,livePixels);
            lcd.show(ok?livePixels:null,slots[slot]+"  /  "+tr("WAITING","ОЖИДАНИЕ"));
        }
        ui.postDelayed(this,lcd!=null&&!running?40:200);
    }};
    public void report(String text){Toast.makeText(host,localError(text),Toast.LENGTH_LONG).show();}
    public void frame(byte[] pixels){if(running&&lcd!=null)lcd.show(pixels,"");}
    public void state(boolean active){
        running=active;busy=false;expanded=false;tab=active?0:1;draw();
        if(active && resumed && root==null)fallback();
    }
    void stopMini(){if(busy||running){busy=true;release();mini.stop();}}
    void confirm(String message,Runnable task){
        new AlertDialog.Builder(host).setTitle("Flycast Duo").setMessage(message)
          .setNegativeButton(tr("Cancel","Отмена"),null)
          .setPositiveButton(tr("OK","ОК"),(d,i)->task.run()).show();
    }
    interface Task {void run() throws IOException;}
    void safely(Task task){
        try{task.run();}catch(IOException|RuntimeException e){report(e.getMessage()==null?e.toString():e.getMessage());}
    }
    void cards(){
        ScrollView scroll=new ScrollView(ctx);LinearLayout list=box(false);scroll.addView(list);add(root,scroll,1);
        String title=tr("No local card","Локальная карта отсутствует");
        try{Card c=new Card(mini.read("work.bin"));title=c.blocks==0?"DATA":c.game+"   ·   "+c.blocks+" BLK";}catch(IOException ignored){}
        fixed(list,label("VMU  /  "+title,16),30);
        String source=prefs.getString("origin","");
        fixed(list,label(source.isEmpty()?tr("Use your own BIN, VMU or GAME VMS","Открой свой BIN, VMU или GAME VMS"):
              tr("Working copy of ","Рабочая копия ")+source,12),24);
        guideRow(list);
        pair(list,tr("Play GAME","Запустить GAME"),()->start(false),tr("VMU BIOS mode","Запуск с BIOS"),()->start(true));
        pair(list,tr("Copy Flycast ","Из Flycast ")+slots[slot],this::detach,tr("Return progress","Вернуть прогресс"),this::restore);
        languageRow(list,true);
        fixed(list,button(tr("All VMU guides","Все инструкции VMU"),this::guideIndex),42);
        pair(list,tr("Open BIN / VMU","Открыть BIN / VMU"),()->picker(OPEN),tr("Open GAME VMS","Открыть GAME VMS"),()->picker(VMS));
        pair(list,tr("Export BIN","Экспорт BIN"),()->picker(EXPORT),tr("Export backup","Копия до возврата"),()->picker(BACKUP));
        pair(list,tr("Import VMU BIOS","Выбрать BIOS VMU"),()->picker(BIOS),tr("Button test","Тест кнопок"),()->safely(()->use(Card.diagnostic(),"TEST",false)));
        fixed(list,label(tr("Close the Dreamcast game before using its card. GAME runs without a BIOS.",
              "Для работы с картой заверши игру Dreamcast. Для GAME не нужен BIOS."),12),42);
    }
    void pair(LinearLayout list,String one,Runnable do1,String two,Runnable do2){
        LinearLayout row=box(true);fixed(list,row,49);
        add(row,button(one,do1),1);add(row,button(two,do2),1);
    }
    boolean idle(){
        if(!game.isEmpty()||!JNIdc.guiIsContentBrowser()){
            report(tr("Stop Dreamcast and return to the game list first.","Сначала заверши игру Dreamcast и вернись в список игр."));return false;
        }
        return true;
    }
    void start(boolean firmware){
        if(!idle()||running||busy)return;
        if(net.armed||net.pending){report(tr("Cancel Online first","Сначала отмени сеанс во вкладке Сеть"));return;}
        busy=true;expanded=false;draw();mini.launch(firmware);
    }
    void detach(){
        if(!idle())return;
        safely(()->{
            byte[] data=card(slot);
            if(data==null)throw new IOException(tr("Open and exit a game with this VMU first, or import a BIN.",
                    "Запусти и закрой игру с этой VMU или открой BIN."));
            use(data,slots[slot],true);
        });
    }
    void use(byte[] data,String source,boolean linked)throws IOException{
        Card c=new Card(data);
        Runnable run=()->safely(()->{
            if(running||busy)return;
            if(mini.file("work.bin").exists())
                Mini.save(mini.file("previous.bin"),mini.read("work.bin"));
            // Clear previous association first. A partial import must never target another card.
            if(!prefs.edit().putString("origin","").putInt("link",-1).commit()) throw new IOException("Storage unavailable");
            Mini.save(mini.file("work.bin"),data);
            if(linked)Mini.save(mini.file("original.bin"),data);
            prefs.edit().putString("origin",source).putInt("link",linked?Arrays.asList(slots).indexOf(source):-1).commit();
            tab=1;draw();
            if(c.blocks==0)report(tr("This card only has saves. Check the VMU guide or another slot.","На карте только сохранения. Проверь подсказку для игры или другой слот."));
        });
        if(mini.file("work.bin").exists())
            confirm(tr("Replace the working copy? Export it first to keep its progress. The original card stays intact.",
                    "Заменить рабочую копию? Сначала экспортируй её, если хочешь сохранить прогресс. Исходная карта останется целой."),run);
        else run.run();
    }
    void restore(){
        if(!idle())return;
        int target=prefs.getInt("link",-1);
        if(target!=slot){report(tr("Select the original Flycast slot. Imported files are export-only.",
            "Выбери исходный слот Flycast. Для импортированных файлов доступен экспорт."));return;}
        confirm(tr("Back up the original and write GAME progress to ","Создать резервную копию и записать прогресс GAME в ")+slots[target]+"?",()->safely(()->{
            if(!idle()||running||busy)return;
            byte[] original=mini.read("original.bin"),work=mini.read("work.bin");
            new Card(original).merge(work,card(target));
            if(Arrays.equals(original,work)){report(tr("No changes","Изменений нет"));return;}
            Mini.save(mini.file("backup.bin"),original);
            if(!commit(target,original,work))throw new IOException(tr("Card unavailable or modified. Export BIN instead.",
                "Карта занята или изменилась. Используй экспорт BIN."));
            Mini.save(mini.file("original.bin"),work);
            report(tr("Progress returned to ","Прогресс записан в ")+slots[target]);
        }));
    }
    void picker(int request){
        safely(()->{
            boolean save=request==EXPORT||request==BACKUP;
            if(save)mini.read(request==BACKUP?"backup.bin":"work.bin");
            Intent i=new Intent(save?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType(save?"application/octet-stream":"*/*");
            if(save)i.putExtra(Intent.EXTRA_TITLE,"Duo-"+(request==BACKUP?"backup-":"")+System.currentTimeMillis()+".bin");
            if(request==GUIDE){
                i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/pdf","image/png","image/jpeg","image/webp"});
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            }
            host.startActivityForResult(i,request);
        });
    }
    boolean result(int request,int result,Intent data){
        if(request<OPEN||request>BACKUP)return false;
        if(result!=Activity.RESULT_OK||data==null||data.getData()==null)return true;
        Uri uri=data.getData();ContentResolver cr=host.getContentResolver();
        safely(()->{
            if(request==EXPORT||request==BACKUP){
                byte[] backup=mini.read(request==BACKUP?"backup.bin":"work.bin");
                try(OutputStream out=cr.openOutputStream(uri,"wt")){if(out==null)throw new IOException();out.write(backup);}
                report(tr("Export complete","Экспорт завершён"));return;
            }
            if(request==GUIDE){
                try{cr.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(SecurityException ignored){}
                prefs.edit().putString(k("guide"),uri.toString()).putInt(k("page"),0).apply();
                tab=4;draw();return;
            }
            byte[] buf=Card.read(cr.openInputStream(uri),Card.SIZE);
            if(request==BIOS) {
                if(buf.length!=65536)throw new IOException("VMU BIOS · 64 KiB");
                Mini.save(mini.file("vmu.rom"),buf);report("VMU BIOS · 64 KiB");return;
            }
            if(request==VMS)use(Card.fromGame(buf,"DUO GAME"),"VMS",false);
            else use(buf,"BIN",false);
        });
        return true;
    }
    void panel(){
        ScrollView sc=new ScrollView(ctx);LinearLayout l=box(false);sc.addView(l);add(root,sc,1);
        languageRow(l,false);
        pair(l,tr("Pause / resume","Пауза / Продолжить"),()->action(1),tr("Flycast menu","Меню Flycast"),()->action(0));
        pair(l,tr("Save state","Сохранить"),()->confirm(tr("Save in current slot?","Сохранить в текущий слот?"),()->action(2)),
             tr("Load state","Загрузить"),()->confirm(tr("Load current slot?","Загрузить текущий слот?"),()->action(3)));
        pair(l,tr("Next slot","Сменить слот"),()->action(4),tr("Fast forward","Ускорение"),()->action(5));
        pair(l,tr("Screenshot","Снимок экрана"),()->action(6),"RetroAchievements",()->action(7));
        pair(l,tr("Change disc · menu","Смена диска · меню"),()->action(0),tr("Duo releases","Выпуски Duo"),()->safely(()->host.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/Krystovirus/Flycast-Duo/releases")))));
        pair(l,tr("Toggle second display","Вкл/выкл второй экран"),()->{
            prefs.edit().putBoolean("dual",!prefs.getBoolean("dual",true)).apply();refresh();
        },tr("Reset this profile","Сбросить профиль"),()->{
            prefs.edit().remove(k("tab")).remove(k("slot")).apply();slot=0;tab=0;draw();
        });
        fixed(l,button((prefs.getBoolean("gameOnly",false)?"✓  ":"")+tr("Second display only during play","Второй экран только во время игры"),()->{
            prefs.edit().putBoolean("gameOnly",!prefs.getBoolean("gameOnly",false)).apply();refresh();draw();
        }),44);
        BatteryManager bm=host.getSystemService(BatteryManager.class);
        Intent st=host.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int temp=st!=null?st.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,0):0;
        fixed(l,label(tr("Battery","Батарея")+"   "+bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)+"%     "+temp/10f+" °C",13),29);
    }
    void mouse(int x,int y,int button){InputDeviceManager.getInstance().touchMouseEvent(x,y,button);}
    void pad(){
        TextView t=label(tr("Aim and hold to fire  ·  Select light gun or mouse in Flycast",
                 "Касание — прицел и выстрел  ·  Выбери пистолет или мышь в Flycast"),14);
        t.setBackground(bg(tile));add(root,t,1);
        t.setOnTouchListener((v,e)->{
            int a=e.getActionMasked();
            clicking=a!=MotionEvent.ACTION_UP && a!=MotionEvent.ACTION_CANCEL;
            mouseX=Math.max(0,Math.min(top.getWidth()-1,(int)(top.getWidth()*e.getX()/v.getWidth())));
            mouseY=Math.max(0,Math.min(top.getHeight()-1,(int)(top.getHeight()*e.getY()/v.getHeight())));
            mouse(mouseX,mouseY,clicking?1:0);return true;
        });
        fixed(root,button(tr("Reload  ·  right click","Перезарядка  ·  правая кнопка"),()->{mouse(mouseX,mouseY,2);clicking=true;ui.postDelayed(this::release,75);}),45);
    }
    void note(){
        String key=k("notes");EditText edit=new EditText(host);edit.setMinLines(4);
        edit.setText(prefs.getString(key,""));
        new AlertDialog.Builder(host).setTitle(tr("Game notes","Заметки к игре")).setView(edit)
            .setPositiveButton(tr("OK","ОК"),(d,i)->{prefs.edit().putString(key,edit.getText().toString()).apply();draw();})
            .setNegativeButton(tr("Cancel","Отмена"),null).show();
    }
    void guide(){
        LinearLayout row=box(true);fixed(root,row,40);
        add(row,button("PDF / PNG",()->picker(GUIDE)),2);
        add(row,button(tr("Notes","Заметки"),this::note),1.6f);
        page=prefs.getInt(k("page"),0);
        add(row,button("‹",()->goPage(-1)),1);add(row,label(""+(page+1),14),1);add(row,button("›",()->goPage(1)),1);
        String note=prefs.getString(k("notes"),"");
        if(!note.isEmpty()){
            ScrollView notes=new ScrollView(ctx);TextView n=label(note,14);n.setMaxLines(Integer.MAX_VALUE);
            n.setTextIsSelectable(true);notes.addView(n);add(root,notes,1);
        }
        String id=prefs.getString(k("guide"),null);
        if(id==null){add(root,label(tr("Select a local map or manual for this game","Открой карту или руководство для этой игры"),14),2);return;}
        document=Uri.parse(id);
        ContentResolver cr=host.getContentResolver();
        try{
            if("application/pdf".equals(cr.getType(document))){
                try(ParcelFileDescriptor fd=cr.openFileDescriptor(document,"r");PdfRenderer doc=new PdfRenderer(fd)){
                    page=Math.max(0,Math.min(doc.getPageCount()-1,page));
                    prefs.edit().putInt(k("page"),page).apply();
                    try(PdfRenderer.Page p=doc.openPage(page)){
                        float factor=1800f/Math.max(p.getWidth(),p.getHeight());
                        image=Bitmap.createBitmap(Math.max(1,(int)(p.getWidth()*factor)),Math.max(1,(int)(p.getHeight()*factor)),Bitmap.Config.ARGB_8888);
                        image.eraseColor(Color.WHITE);p.render(image,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    }
                }
            }else{
                BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
                try(InputStream in=cr.openInputStream(document)){BitmapFactory.decodeStream(in,null,opts);}
                opts.inJustDecodeBounds=false;opts.inSampleSize=1;
                while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>2200)opts.inSampleSize*=2;
                try(InputStream in=cr.openInputStream(document)){image=BitmapFactory.decodeStream(in,null,opts);}
                if(image==null)throw new IOException();
            }
            ImageView v=new ImageView(ctx);v.setImageBitmap(image);v.setScaleType(ImageView.ScaleType.FIT_CENTER);add(root,v,3);
            v.setOnTouchListener(new View.OnTouchListener(){
                public boolean onTouch(View view,MotionEvent e){
                    boolean zoom=e.getActionMasked()!=MotionEvent.ACTION_UP&&e.getActionMasked()!=MotionEvent.ACTION_CANCEL;
                    view.setPivotX(e.getX());view.setPivotY(e.getY());view.setScaleX(zoom?2.3f:1f);view.setScaleY(zoom?2.3f:1f);return true;
                }
            });
        }catch(IOException|RuntimeException e){add(root,label(tr("Reopen the guide","Открой руководство заново"),14),1);}
    }
    void goPage(int delta){prefs.edit().putInt(k("page"),Math.max(0,page+delta)).apply();draw();}
}
