package org.irccom.sqlite;

import org.irccom.sqlite.model.Server;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerConflictTest {

    private final Server libera = new Server(1, "Libera", "irc.libera.chat", "6697");

    @Test
    void sameNameIsADuplicate() {
        assertTrue(new Server(" libera ", "other.host", "6667").conflictsWith(libera));
    }

    @Test
    void sameHostAndPortIsADuplicate() {
        assertTrue(new Server("Another name", "IRC.Libera.Chat", "6697").conflictsWith(libera));
    }

    @Test
    void sameHostOtherPortIsNotADuplicate() {
        assertFalse(new Server("Libera plain", "irc.libera.chat", "6667").conflictsWith(libera));
    }

    @Test
    void editingAServerDoesNotConflictWithItself() {
        assertFalse(new Server(1, "Libera", "irc.libera.chat", "6697").conflictsWith(libera));
        assertTrue(new Server(2, "Libera", "x", "1").conflictsWith(libera));
    }
}
