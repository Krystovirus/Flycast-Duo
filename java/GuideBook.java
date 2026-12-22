// SPDX-License-Identifier: GPL-2.0-or-later
package com.flycast.emulator;

import java.util.ArrayList;
import java.util.Locale;

// Offline. Never infer that a game has no VMU program just because a card holds DATA.
final class GuideBook {
    static final ArrayList<GuideBook> all=new ArrayList<>();
    static final String NONE="none", UNKNOWN="unknown", EMPTY="empty", ARCADE="arcade";
    final String key, title, program, ids, names, en, ru;
    final boolean separate;
    private GuideBook(String key,String title,String program,String ids,String names,String en,String ru,boolean separate){
        this.key=key;this.title=title;this.program=program;this.ids=" "+ids+" ";
        this.names=title+"|"+names;this.en=en;this.ru=ru;this.separate=separate;
        all.add(this);
    }
    static void disc(String key,String game,String mini,String ids,String aliases,String en,String ru){
        new GuideBook(key,game,mini,ids,aliases,en,ru,false);
    }
    static void file(String key,String game,String mini,String ids,String aliases,String en,String ru){
        new GuideBook(key,game,mini,ids,aliases,en,ru,true);
    }
    static void none(String game,String ids,String aliases){
        new GuideBook(NONE+":"+game,game,"",ids,aliases,"","",false);
    }
    static {
        disc("sa2","Sonic Adventure 2","Chao Adventure 2","MK51117 MK5111750 HDR0165","Sonic Adventure II",
            "Find the Chao Key in a Chao Container and finish the stage. In Chao World enter the garden. Carry a hatched Chao to the big VMU and step on its red button. Choose the option to take the Chao out, then select a VMU with 128 free blocks. Do not select Goodbye.",
            "Найди Chao Key в ящике Chao Container и заверши уровень. В Chao World зайди в сад. Возьми вылупившегося Чао, поднеси к большой VMU и встань на красную кнопку. Выбери перенос Чао на VMU со 128 свободными блоками. Не выбирай Goodbye.");
        disc("sa1","Sonic Adventure","Chao Adventure","MK51000 MK5100050 HDR0001 HDR0043","Sonic Adventure International",
            "1. Station Square → hotel → left elevator → Chao Garden. Wait for an egg to hatch.\n\n2. Pick up the Chao with Y. Carry it to the giant VMU. Jump onto the red button, stand still and put the Chao down with Y.\n\n3. Select A1 (128 free blocks) or another free VMU and press A. After returning progress, jump on the button empty-handed to retrieve the Chao.",
            "1. В Station Square зайди в отель. Левый лифт в холле ведёт в Chao Garden. Подожди, пока из яйца вылупится Чао.\n\n2. Подними Чао кнопкой Y. Неси к огромной VMU. Запрыгни на красную кнопку, остановись и поставь Чао кнопкой Y.\n\n3. Выбери A1 (128 свободных блоков) или другую свободную VMU и нажми A. Когда вернёшь прогресс, запрыгни на кнопку с пустыми руками, чтобы забрать Чао.");
        disc("soa","Skies of Arcadia","Pinta Quest","MK51052","Eternal Arcadia",
            "On Sailors’ Island talk to Pinta at the shops. Outside battle press X for Status → Pinta Quest. Dispatch Pinta to a VMU with 83 free blocks. After returning progress, use Pinta Quest to recall him.",
            "На Sailors’ Island поговори с Пинтой в торговой лавке. Вне боя нажми X → Status → Pinta Quest. Отправь Пинту на VMU с 83 свободными блоками. После возврата прогресса забери его через Pinta Quest.");
        disc("gt","Sega GT","Pocket GT","MK51053 MK5105350","Sega Grand Touring",
            "In Championship mode open Mini-Game → Download. Select a VMU with 128 free blocks. Use Upload in the same menu only after returning your progress to Flycast.",
            "В режиме Championship выбери Mini-Game → Download и карту со 128 свободными блоками. Для переноса результатов используй Upload в том же меню после возврата прогресса в Flycast.");
        disc("zombie","Zombie Revenge","Raising Game","MK51038 MK5103850 HDR0026","",
            "Open Training Room and choose to download the Raising Game. Select a character to train and a VMU with 110 free blocks. The trained character is for Fighting Mode.",
            "Открой Training Room и выбери загрузку Raising Game. Укажи персонажа для тренировки и VMU со 110 свободными блоками. Подготовленного персонажа можно использовать в Fighting Mode.");
        disc("ts","Time Stalkers","VMU Device","MK51011 MK5101153","Climax Landers",
            "Buy a mini-game in a store. Visit the Monster House and use the VMU Device → Download Game. Select the purchased program and its destination VMU.",
            "Купи мини-игру в магазине. Зайди в Monster House, подойди к VMU Device и выбери Download Game. Укажи купленную игру и карту.");
        disc("trick","TrickStyle","TrickStyle Junior","T8102N","Trick Style",
            "On the main menu choose VMU Game with A. Confirm the destination VMU to download TrickStyle Junior.",
            "В главном меню выдели VMU Game и нажми A. Подтверди карту для записи TrickStyle Junior.");
        disc("ps","Power Stone","Power Stone Mini","T36801D50 T1201N","",
            "Play Arcade to unlock the extras. In Power Stone Collection check pages 6–8. Select an unlocked mini-game and press A to download it. Keep 128 blocks free.",
            "Проходи Arcade, чтобы открывать дополнения. В Power Stone Collection открой страницы 6–8. Выбери открытую мини-игру и нажми A для записи. Нужно 128 свободных блоков.");
        disc("namco","Namco Museum","Pac-It","","",
            "On the main menu press Start for Options. Use the D-pad to select Save mini-game to VMU and confirm the card.",
            "На главном экране нажми Start для входа в Options. Крестовиной выбери Save mini-game to VMU и подтверди карту.");
        disc("tech","Tech Romancer","Love & Punch / Mugen Gattai / Janken Fight","T7009D50","Choukou Senki Kikaioh|Chokosenki Kikaioh",
            "In Tatsumi Techno Dome choose Mini-Game 1 for Love & Punch. Complete Story Mode with four different characters for the second game or all eight heroes for the third. Download one unlocked game to the VMU.",
            "В Tatsumi Techno Dome выбери Mini-Game 1 для Love & Punch. Для второй игры пройди Story Mode четырьмя разными персонажами, для третьей — всеми восемью героями. Запиши одну открытую игру на VMU.");
        disc("quake","Quake III Arena","Maze","","Quake 3 Arena",
            "Old guides report a maze after finishing the campaign on any difficulty. This is unconfirmed. Keep a VMU available for the end-game download. If your edition never writes a GAME, a settings save alone will not launch.",
            "По старым гайдам лабиринт открывается после кампании на любой сложности. Это не подтверждено. Оставь карту подключённой для записи в конце игры. Если твоя версия не записала GAME, из одного файла настроек игра не запустится.");
        disc("sea","Seaman","Habitat","MK51048","",
            "Choose a spare VMU when starting a habitat. Confirm creation only on the correct card. Save and exit normally. Look for the habitat program on that card. Two-VMU cable exchange is not emulated.",
            "При создании среды обитания выбери отдельную VMU. Подтверди создание только на нужной карте. Сохранись и выйди штатно. Ищи программу на этой карте. Обмен по кабелю между двумя VMU не поддерживается.");
        file("shenmue","Shenmue","Shenmue Goodies","MK51059 MK5105950 HDR0016","",
            "This animation viewer came from Passport disc → Everyone’s Space → Shenmue Goodies. The original service is offline. Use a previously saved GAME or a card that already has it.",
            "Просмотрщик анимаций распространялся с диска Passport через Everyone’s Space → Shenmue Goodies. Исходный сервис закрыт. Подойдёт ранее сохранённая программа GAME или карта с ней.");
        file("evil","Evil Twin","Fat Rain / Glucky Laby / Paper Attack / Swampy","","",
            "These four extras were published separately online. The retail disc does not have a download menu. Select one of the separate VMU programs.",
            "Эти четыре дополнения выходили отдельно в интернете. На диске нет меню их переноса. Выбери одну из отдельных программ для VMU.");
        file("soul","SoulCalibur","VMU extras","","Soul Calibur",
            "The Japanese release had separate VMU downloads, including a text adventure and a 3-in-1 pack. Use an existing VMU program. The fighter animation alone is not a GAME.",
            "Для японской версии отдельно выходили текстовое приключение и сборник из трёх игр. Используй уже полученную программу. Анимация бойца на LCD сама по себе не запускается.");
        file("pop","Pop’n Music","Pop’n Music Anywhere","","Popn Music",
            "Pick a Pop’n Music Anywhere program for the song you want. Use the VMU game file, not a high-score save.",
            "Выбери программу Pop’n Music Anywhere с нужной песней. Понадобится файл игры для VMU. Таблица рекордов не подойдёт.");
        file("bus","Tokyo Bus Guide","Traffic Signs Quiz","","Tokyo Bus Annai|Tokyo Bus Guide",
            "Use the VMU quiz program for the Japanese game. The driving records file is not the quiz.",
            "Нужна викторина о дорожных знаках для японской версии. Файл рекордов вождения её не содержит.");
        file("godzilla","Godzilla Generations","Dream Battle","","",
            "Use an existing card with Atsumete Godzilla or a Dream Battle VMU program. The Dreamcast VS mode alone does not start the handheld game.",
            "Возьми карту с Atsumete Godzilla или программой Dream Battle. Сам режим VS на Dreamcast не запускает портативную игру.");
        file("sakura","Cardcaptor Sakura","Breakout / Oyatu / Tobakero","","Card Captor Sakura|Tomoyo no Video Dai",
            "Choose a VMU game from Tomoyo no Video Daisakusen, for example Breakout. Select its GAME file or a card containing it.",
            "Выбери одну из игр для VMU из Tomoyo no Video Daisakusen, например Breakout. Открой её файл GAME или карту, на которой она уже установлена.");
        file("ps2","Power Stone 2","VMU Items","T36812D50 T1211N T1218M","",
            "This sequel uses VMU Items. Save items for a character from the Item Shop and check the same card. The three arcade mini-games belong to the first Power Stone. Only GAME files run here.",
            "В этой части есть VMU Items. Сохрани предметы персонажа в Item Shop и проверь ту же карту. Три аркадные мини-игры относятся к первой Power Stone. Здесь запускаются только файлы GAME.");
        none("Crazy Taxi","MK51035","");
        none("Crazy Taxi 2","MK51136 MK5113650 HDR0159","");
        none("Sonic Shuffle","MK51060 MK5106050","");
        none("Jet Set Radio","MK51058 MK5105850 HDR0078","Jet Grind Radio");
        none("NBA 2K","","");
        none("NBA 2K1","","");
        none("NBA 2K2","","");
        none("F355 Challenge","","Ferrari F355 Challenge");
        none("Carrier","T44901D50 T5701N","");
        none("Dino Crisis","","");
        none("Virtua Tennis","MK51054 MK5105450","Power Smash");
        none("Virtua Tennis 2","MK5118650","Tennis 2K2|Power Smash 2");
        none("Resident Evil Code Veronica","T1204N","Biohazard Code Veronica");
        none("Resident Evil 2","","Biohazard 2");
        none("Resident Evil 3","","Biohazard 3");
        none("Sega Rally 2","MK51019 HDR0010","");
        none("Pen Pen TriIcelon","","Pen Pen Tri Icelon");
        none("Super Magnetic Neo","","Super Magnetic Niuniu");
        none("Shenmue II","MK5118450 HDR0164","Shenmue 2");
        none("SoulCalibur (US / EU)","T1401D50 T1401N","Soulcalibur USA|Soulcalibur Europe|Soul Calibur USA|Soul Calibur Europe");
    }
    static GuideBook lookup(String key){
        for(GuideBook g:all)if(g.key.equals(key))return g;
        return null;
    }
    static String normalize(String s){
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+"," ").trim();
    }
    static String identify(String id,String hint){
        if(id.isEmpty())return EMPTY;
        if(hint.equals("@arcade"))return ARCADE;
        String code=normalize(id).replace(" ","").toUpperCase(Locale.ROOT);
        if(!code.isEmpty())for(GuideBook g:all)if(g.ids.contains(" "+code+" "))return g.key;
        for(String t:hint.split("\n")){
            String n=normalize(t);
            if(n.isEmpty())continue;
            String words=" "+n+" ";
            if(words.matches(".* (trial|demo|preview|taikenban|maxi(mum)? impact) .*"))return UNKNOWN;
            int longest=0;
            GuideBook best=null;
            for(GuideBook g:all)for(String alias:g.names.split("\\|")){
                String a=normalize(alias);
                if(a.isEmpty()||a.length()<=longest)continue;
                if(words.contains(" "+a+" ") || n.replace(" ","").equals(a.replace(" ",""))){
                    best=g;longest=a.length();
                }
            }
            if(best!=null)return best.key;
        }
        return UNKNOWN;
    }
    static String caption(String key,boolean ru){
        if(EMPTY.equals(key))return ru?"Запусти игру, чтобы увидеть подсказку":"Launch a game for VMU tips";
        if(ARCADE.equals(key))return ru?"Аркадная игра без мини-игр VMU":"Arcade game · No standalone VMU games";
        GuideBook g=lookup(key);
        if(g==null)return ru?"Нет данных о мини-играх VMU":"VMU mini-games unknown";
        return g.title+"  ·  "+(g.program.isEmpty()?(ru?"Нет мини-игр VMU":"No VMU mini-games"):g.program);
    }
    String instructions(boolean russian,String slot){
        String body=russian?ru:en;
        if(separate)return body+(russian?
            "\n\nЗаверши игру Dreamcast. В «Картах» выбери «Открыть GAME VMS» или «Открыть BIN / VMU» для полной карты. Затем нажми «Запустить GAME». Для импорта из файла используй «Экспорт BIN», чтобы сохранить результат.":
            "\n\nExit to the game list. In Cards choose Open GAME VMS or Open BIN / VMU for a full card, then Play GAME. Use Export BIN to keep a copy of progress for imported files.");
        return body+(russian?
            "\n\nВыбери карту без другой мини-игры. Дождись записи и выйди в список игр Flycast. Проверь слот на вкладке VMU. Сейчас выбран "+slot+".\n\nКарты → Из Flycast "+slot+" → Запустить GAME. После игры нажми «Завершить» → «Вернуть прогресс». Не загружай старое состояние эмулятора.":
            "\n\nUse a card without another mini-game. Wait for writes to finish and exit to the Flycast game list. Select the matching slot on the VMU tab. Currently selected: "+slot+".\n\nCards → Copy Flycast "+slot+" → Play GAME. When done, Finish → Return progress. Do not load an older save state.");
    }
}
