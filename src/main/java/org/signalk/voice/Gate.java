package org.signalk.voice;

import java.util.Locale;

final class Gate {
    private long until;
    static String clean(String s) {
        return s.toLowerCase(Locale.US).trim().replaceAll("\\s+", " ");
    }
    String accept(String phrase, String speech, long now, boolean manual) {
        String wake = "", line = clean(speech);
        for (String choice : phrase.split(",")) {
            String candidate = clean(choice);
            if (candidate.length() > wake.length() &&
                (line.equals(candidate) || line.startsWith(candidate + " "))) wake = candidate;
        }
        if (line.isEmpty() || clean(phrase.replace(",", "")).isEmpty()) return null;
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
