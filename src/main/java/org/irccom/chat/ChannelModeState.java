package org.irccom.chat;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Which topic-bar mode buttons are shown as active for a channel's current modes.
 */
public final class ChannelModeState {

    /** Toggle buttons in topic-bar order; L (limit) and K (key) are also shown active when set. */
    public static final String TOGGLES = "tnsipm";
    public static final String BUTTONS = "tnsipmblk";

    private ChannelModeState() {
    }

    /** Button letter (lower case) → active, for the letters in {@link #BUTTONS}. B is never "active". */
    public static Map<Character, Boolean> from(Collection<Character> activeModes) {
        Map<Character, Boolean> state = new LinkedHashMap<>();
        for (char c : BUTTONS.toCharArray()) {
            state.put(c, c != 'b' && activeModes.contains(c));
        }
        return state;
    }

    /** Polish tooltip for a mode button. */
    public static String tooltip(char mode) {
        switch (mode) {
            case 't':
                return "T – tylko operatorzy mogą zmieniać temat (+t)";
            case 'n':
                return "N – brak wiadomości spoza kanału (+n)";
            case 's':
                return "S – kanał tajny, niewidoczny na liście (+s)";
            case 'i':
                return "I – wejście tylko na zaproszenie (+i)";
            case 'p':
                return "P – kanał prywatny (+p)";
            case 'm':
                return "M – kanał moderowany, piszą tylko osoby z głosem (+m)";
            case 'b':
                return "B – lista zbanowanych użytkowników";
            case 'l':
                return "L – limit liczby użytkowników (+l)";
            case 'k':
                return "K – hasło kanału (+k)";
            default:
                return "";
        }
    }
}
