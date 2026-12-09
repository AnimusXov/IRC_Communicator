package org.irccom.irc.listener;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class NickFallbackListenerTest {

    @Test
    void rejectedPrimaryNickFallsBackToAlternative() {
        assertEquals("kot_", NickFallbackListener.nextNick("kot", "kot", " kot_ "));
        assertEquals("kot_", NickFallbackListener.nextNick("KOT", "kot", "kot_"));
    }

    @Test
    void noAlternativeOrAlternativeAlsoRejectedKeepsDefault() {
        assertNull(NickFallbackListener.nextNick("kot", "kot", ""));
        assertNull(NickFallbackListener.nextNick("kot", "kot", null));
        assertNull(NickFallbackListener.nextNick("kot_", "kot", "kot_"));
        assertNull(NickFallbackListener.nextNick("kot", "kot", "Kot"));
    }
}
