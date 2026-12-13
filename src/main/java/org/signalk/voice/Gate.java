package org.signalk.voice;

import java.util.Locale;

final class Gate {
    private long until;
    static String clean(String s) {
        return s.toLowerCase(Locale.US).trim().replaceAll("\\s+", " ");
    }
    String accept(String phrase, String speech, long now, boolean manual) {
        String wake = clean(phrase), line = clean(speech);
        if (line.isEmpty() || wake.isEmpty()) return null;
        if (line.equals(wake)) {
            until = now + 6000;
            return "";
        }
        boolean prefixed = line.startsWith(wake + " ");
        if (!manual && !prefixed && now >= until) return null;
        until = 0;
        return prefixed ? line.substring(wake.length()+1) : line;
    }
}
