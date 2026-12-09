package org.irccom.irc;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConnectTest {

    @Test
    void usesConfiguredPort() {
        assertEquals(6667, Connect.parsePort("6667"));
        assertEquals(6697, Connect.parsePort(" 6697 "));
    }

    @Test
    void invalidPortFallsBackToTlsPort() {
        assertEquals(Connect.TLS_PORT, Connect.parsePort(null));
        assertEquals(Connect.TLS_PORT, Connect.parsePort(""));
        assertEquals(Connect.TLS_PORT, Connect.parsePort("abc"));
        assertEquals(Connect.TLS_PORT, Connect.parsePort("70000"));
    }
}
