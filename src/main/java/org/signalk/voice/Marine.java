package org.signalk.voice;

import java.util.*;

final class Marine {
    static List<String> phrases(boolean marine) {
        List<String> list=new ArrayList<>();
        for(String p:new String[]{"hey","okay","hello"})
            for(String n:new String[]{"boatswain","boson","sugar shack"}) list.add(p+" "+n);
        if(marine) {
            String[] names={"sea zone","see zone","c zone","inverter","charger","inverter charger",
                "alternator","port alternator","starboard alternator","solar panels","batteries",
                "battery voltage","salon lights","galley lights","galley stove light","bimini lights",
                "anchor light","stereo","fridge","port water heater","cockpit lights","water maker",
                "starlink","bilge pump","fusion","windlass","radar","autopilot"};
            for(String a:new String[]{"turn on","turn off","is the","what is the","check the"})
                for(String n:names) list.add(a+" "+n);
            for(String n:names) for(String t:new String[]{"on","off","current","voltage","status"})
                list.add(n+" "+t);
            Collections.addAll(list,"how much solar are we making","what is the water depth",
                "what is the apparent wind speed","skip this song","pause music","activate day cruising",
                "activate night cruising","activate anchored","activate sleep","dim salon lights to fifty percent",
                "what is the state of the batteries");
        }
        list.add("[unk]");
        return list;
    }
    static String prefix(String line) {
        for(String p:phrases(false))
            if(!p.equals("[unk]") && (line.equals(p)||line.startsWith(p+" "))) return p;
        return "";
    }
}
