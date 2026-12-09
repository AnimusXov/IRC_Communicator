package org.irccom.chat;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LayoutHelpersTest {

    @Test
    void polishPlurals() {
        assertEquals("osoba", PolishPlural.choose(1, "osoba", "osoby", "osób"));
        for (int n : new int[]{2, 3, 4, 22, 23, 24, 102}) {
            assertEquals("osoby", PolishPlural.choose(n, "osoba", "osoby", "osób"), String.valueOf(n));
        }
        for (int n : new int[]{0, 5, 11, 12, 13, 14, 15, 21, 25, 111, 112}) {
            assertEquals("osób", PolishPlural.choose(n, "osoba", "osoby", "osób"), String.valueOf(n));
        }
        assertEquals("1 osoba, 1 op", PolishPlural.peopleHeader(1, 1));
        assertEquals("3 osoby, 0 op", PolishPlural.peopleHeader(3, 0));
        assertEquals("12 osób, 2 op", PolishPlural.peopleHeader(12, 2));
    }

    @Test
    void modeButtonsFollowChannelModes() {
        Map<Character, Boolean> state = ChannelModeState.from(Set.of('t', 'n', 'k', 'b', 'x'));
        assertEquals(List.of('t', 'n', 's', 'i', 'p', 'm', 'b', 'l', 'k'), List.copyOf(state.keySet()));
        assertTrue(state.get('t'));
        assertTrue(state.get('n'));
        assertTrue(state.get('k'));
        assertFalse(state.get('s'));
        assertFalse(state.get('l'));
        assertFalse(state.get('b'), "B opens the ban list and is never shown as active");
        assertTrue(ChannelModeState.from(Set.of()).values().stream().noneMatch(Boolean::booleanValue));
        assertTrue(ChannelModeState.tooltip('m').contains("+m"));
    }

    @Test
    void nickColumnCutsWithEllipsis() {
        assertEquals("bob", NickColumn.fit("bob", 14));
        assertEquals("exactly14chars", NickColumn.fit("exactly14chars", 14));
        assertEquals("averyverylong…", NickColumn.fit("averyverylongnickname", 14));
        assertEquals(14, NickColumn.fit("averyverylongnickname", 14).length());
        assertEquals("", NickColumn.fit(null, 14));
    }
}
