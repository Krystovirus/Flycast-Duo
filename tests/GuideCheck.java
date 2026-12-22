// SPDX-License-Identifier: GPL-2.0-or-later
package com.flycast.emulator;
import java.util.HashSet;

public final class GuideCheck {
    static void check(String id,String hint,String want){
        String got=GuideBook.identify(id,hint);
        if(!want.equals(got))throw new AssertionError(id+" "+hint+" => "+got);
    }
    public static void main(String[] args){
        HashSet<String> keys=new HashSet<>();
        int count=0;
        for(GuideBook g:GuideBook.all){
            if(!keys.add(g.key))throw new AssertionError(g.key);
            check("unknown",g.title,g.key);
            for(String code:g.ids.trim().split(" "))if(!code.isEmpty())check(code,"Sonic Adventure",g.key);
            if(!g.program.isEmpty()){
                count++;
                if(g.ru.isEmpty()||g.en.isEmpty())throw new AssertionError(g.key);
                if(!g.separate&&!g.instructions(true,"B1").contains("Из Flycast B1"))throw new AssertionError(g.key);
            }
        }
        check("MK-51000","unrelated","sa1");
        check("mk-5100050","unrelated","sa1");
        check("MK-51117","Sonic Adventure","sa2");
        check("custom","SONIC ADVENTURE 2   \ntrack01.bin","sa2");
        check("custom","\nEternal Arcadia (Disc 1).chd","soa");
        check("custom","Power Stone 2 (USA).chd","ps2");
        check("custom","Sonic Adventure 2 Trial","unknown");
        check("custom","Shenmue II (Europe)","none:Shenmue II");
        check("NAOMI","@arcade","arcade");
        check("custom","Some unrelated game","unknown");
        check("","","empty");
        System.out.println("PASS: "+count+" VMU help entries, "+(keys.size()-count)+" without mini-games, serials, variants, unknown, arcade, neutral");
    }
}
