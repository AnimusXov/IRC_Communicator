package org.irccom.irc;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConnectTest {

    @Test
    void usesConfiguredPort() {
        assertEquals(6667, Connect.parsePort("6667", true));
        assertEquals(6697, Connect.parsePort(" 6697 ", false));
    }

    @Test
    void invalidPortFallsBackToDefaultForTransport() {
        assertEquals(Connect.TLS_PORT, Connect.parsePort(null, true));
        assertEquals(Connect.TLS_PORT, Connect.parsePort("", true));
        assertEquals(Connect.PLAIN_PORT, Connect.parsePort("abc", false));
        assertEquals(Connect.PLAIN_PORT, Connect.parsePort("70000", false));
    }
}
